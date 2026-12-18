"""FLOCK S5 backend.   Run from the s5/ folder:
    uvicorn backend.main:app --host 0.0.0.0 --port 8000 --reload
"""
import asyncio
import json
import os
import pathlib
import threading
import time
from contextlib import asynccontextmanager

from fastapi import FastAPI, HTTPException, WebSocket, WebSocketDisconnect
from fastapi.responses import FileResponse, RedirectResponse
from pydantic import BaseModel

from flock_core.building import Building
from flock_core.events import Event, EventType
from flock_core.routing import Router, assign_exits, reachability_audit
from backend import db, rescue
from backend.validation import Profile, UserId, normalize_user_id

BUILDINGS_DIR = pathlib.Path(__file__).resolve().parents[1] / "buildings"
STATIC = pathlib.Path(__file__).resolve().parent / "static"
MQTT_HOST = os.getenv("MQTT_HOST")          # e.g. localhost  (unset = run without MQTT)
MAX_SOCKETS_PER_USER = 3                    # a phone that reconnects briefly has 2; more is abuse


# ---------------------------------------------------------------- state per building
class State:
    def __init__(self, path: pathlib.Path):
        self.raw = json.loads(path.read_text(encoding="utf-8"))
        self.building = Building.load(path)
        self.router = Router(self.building)
        self.alarm = False
        self.alarm_at = 0.0
        self.people: dict[str, dict] = {}       # user_id -> {node, floor, profile, status, ...}
        self.routes: dict[str, dict | None] = {}
        self.alerts: list[dict] = []
        self.flags: list[dict] = []
        self.sockets: dict[WebSocket, str | None] = {}   # socket -> user_id (None = observer)

    def active(self):
        return [(u, p["node"], p["profile"]) for u, p in self.people.items() if p["status"] != "SAFE"]

    def recompute(self):
        b = self.building
        b.occupancy = {}
        for _, node, _ in self.active():
            b.occupancy[node] = b.occupancy.get(node, 0) + 1
        self.router.recompute()
        self.routes = assign_exits(self.router, self.active()) if self.alarm else {}

    def alert(self, level, message):
        self.alerts.insert(0, {"level": level, "message": message, "ts": time.time()})
        del self.alerts[30:]


STATES = {p.stem: State(p) for p in BUILDINGS_DIR.glob("*.json") if p.stem != "beacon_calibration"}


def state(bid: str) -> State:
    if bid not in STATES:
        raise HTTPException(404, f"unknown building {bid}")
    return STATES[bid]


async def broadcast(st: State, e: Event):
    if e.type != EventType.ROUTE_UPDATE:       # routes change constantly; don't flood the DB
        db.log_event(e)
    dead = []
    for ws, uid in list(st.sockets.items()):
        # privacy: a ROUTE_UPDATE belongs to ONE phone - nobody else may receive it
        if e.type == EventType.ROUTE_UPDATE and uid != e.value.get("user_id"):
            continue
        try:
            await ws.send_text(e.to_json())
        except Exception:
            dead.append(ws)
    for ws in dead:
        st.sockets.pop(ws, None)


async def push_routes(st: State):
    for uid, r in st.routes.items():
        await broadcast(st, Event(EventType.ROUTE_UPDATE, st.building.building_id,
                                  value={"user_id": uid, **(r or {"path": None})}, source="routing"))


# ---------------------------------------------------------------- applying events
async def apply(e: Event):
    st = state(e.building_id)
    b = st.building
    if e.type == EventType.ZONE_STATE:
        old = b.risk.get(e.node_id, 0.0)
        b.set_risk(e.node_id, e.value["risk"])
        if e.value.get("state") == "FIRE" and old < 0.8:
            st.alert("critical", f"FIRE in {b.nodes[e.node_id].name}")
    elif e.type == EventType.LAYOUT_CHANGE:
        a = e.value["action"]
        if a == "close_edge":
            b.close_edge(*e.edge)
        elif a == "open_edge":
            b.open_edge(*e.edge)
        elif a == "block_exit":
            b.blocked_exits.add(e.node_id)
        elif a == "open_exit":
            b.blocked_exits.discard(e.node_id)
        b.version += 1
        db.save_layout_version(b.building_id, b.version,
                               {"closed_edges": sorted(b.closed_edges), "blocked_exits": sorted(b.blocked_exits)})
        cut = [n for n in reachability_audit(b) if b.nodes[n].type != "exit"]
        if cut:
            names = ", ".join(b.nodes[n].name for n in cut)
            st.alert("critical", f"No exit path from: {names}")
            await broadcast(st, Event(EventType.ALERT, b.building_id, source="audit",
                                      value={"level": "critical", "message": f"No exit path from: {names}",
                                             "nodes": cut}))
    st.recompute()
    await broadcast(st, e)
    if st.alarm:
        await push_routes(st)


# ---------------------------------------------------------------- MQTT bridge (Madlen's simulators -> backend)
def start_mqtt(loop: asyncio.AbstractEventLoop):
    import paho.mqtt.client as mqtt

    def on_message(client, userdata, msg):
        try:
            e = Event.from_json(msg.payload.decode())
            if e.building_id in STATES and e.type in (EventType.ZONE_STATE, EventType.LAYOUT_CHANGE):
                asyncio.run_coroutine_threadsafe(apply(e), loop)
        except Exception as ex:
            print("bad MQTT message:", ex)

    client = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2, client_id="flock-backend")
    client.on_message = on_message
    client.connect(MQTT_HOST, 1883)
    client.subscribe("flock/+/ZONE_STATE")
    client.subscribe("flock/+/LAYOUT_CHANGE")
    threading.Thread(target=client.loop_forever, daemon=True).start()
    print("MQTT connected to", MQTT_HOST)


async def rescue_loop():
    while True:
        await asyncio.sleep(2)
        now = time.time()
        for st in STATES.values():
            st.flags = rescue.evaluate(st, now)


@asynccontextmanager
async def lifespan(app):
    if MQTT_HOST:
        try:
            start_mqtt(asyncio.get_running_loop())
        except OSError as ex:
            print(f"WARNING: MQTT broker at {MQTT_HOST} not reachable ({ex}) - running without sensors")
    task = asyncio.create_task(rescue_loop())
    yield
    task.cancel()


app = FastAPI(title="FLOCK S5", lifespan=lifespan)


# ---------------------------------------------------------------- REST API
class AlarmIn(BaseModel):
    reason: str = "fire"


class LayoutIn(BaseModel):
    action: str                      # close_edge | open_edge | block_exit | open_exit
    u: int | None = None
    v: int | None = None
    exit: int | None = None


class LocationIn(BaseModel):
    user_id: UserId                  # UUID only (422 otherwise)
    node: int
    floor: int = 0
    profile: Profile = "standard"    # standard | wheelchair only (422 otherwise)


class UserIn(BaseModel):
    user_id: UserId
    profile: Profile = "standard"    # validated if sent; the app may include it


@app.get("/")
def root():
    return RedirectResponse("/dashboard")


@app.get("/dashboard")
def dashboard():
    return FileResponse(STATIC / "dashboard.html")


@app.get("/buildings")
def list_buildings():
    return [{"building_id": k, "name": s.building.name, "beacon_uuid": s.building.beacon_uuid}
            for k, s in STATES.items()]


@app.get("/buildings/by_uuid/{uuid}")
def building_by_uuid(uuid: str):
    for s in STATES.values():
        if s.building.beacon_uuid.lower() == uuid.lower():
            return building_file(s.building.building_id)
    raise HTTPException(404, "no building with this beacon UUID")


@app.get("/buildings/{bid}")
def building_file(bid: str):
    """What the app downloads and caches for offline use: plan + current hazards."""
    st = state(bid)
    b = st.building
    return {**st.raw, "live": {"alarm": st.alarm, "risk": b.risk,
                               "closed_edges": sorted(b.closed_edges), "blocked_exits": sorted(b.blocked_exits)}}


@app.get("/buildings/{bid}/state")
def get_state(bid: str):
    st = state(bid)
    b = st.building
    load = {}
    for r in st.routes.values():
        if r:
            load[r["exit"]] = load.get(r["exit"], 0) + 1
    return {
        "alarm": st.alarm, "alarm_age_s": int(time.time() - st.alarm_at) if st.alarm else 0,
        "nodes": [{"id": n.id, "name": n.name, "type": n.type, "x": n.x, "y": n.y,
                   "risk": b.risk.get(n.id, 0.0), "people": b.occupancy.get(n.id, 0),
                   "exit_load": load.get(n.id, 0), "blocked": n.id in b.blocked_exits}
                  for n in b.nodes.values()],
        "edges": [{"u": u, "v": v, "open": b.edge_open(u, v)} for u in b.adj for v in b.adj[u] if u < v],
        "counts": {s: sum(1 for p in st.people.values() if p["status"] == s) for s in ("ACTIVE", "SAFE", "TRAPPED")},
        "flags": st.flags,
        "alerts": st.alerts,
    }


@app.post("/buildings/{bid}/alarm")
async def raise_alarm(bid: str, body: AlarmIn):
    st = state(bid)
    st.alarm, st.alarm_at = True, time.time()
    st.alert("critical", f"ALARM raised ({body.reason})")
    st.recompute()
    await broadcast(st, Event(EventType.ALARM_RAISED, bid, value={"reason": body.reason}, source="operator"))
    await push_routes(st)
    return {"ok": True}


@app.post("/buildings/{bid}/alarm/clear")
async def clear_alarm(bid: str):
    st = state(bid)
    st.alarm = False
    st.people.clear()                 # privacy: forget locations after the emergency
    db.delete_locations(bid)
    # hazards stay: they come from the sensors (type 'clear all' in the sensor simulator)
    st.alert("info", "Alarm cleared - locations deleted")
    st.recompute()
    await broadcast(st, Event(EventType.ALARM_CLEARED, bid, source="operator"))
    return {"ok": True}


@app.post("/buildings/{bid}/layout")
async def layout_change(bid: str, body: LayoutIn):
    state(bid)
    edge = (body.u, body.v) if body.u is not None else None
    await apply(Event(EventType.LAYOUT_CHANGE, bid, node_id=body.exit, edge=edge,
                      value={"action": body.action}, source="operator"))
    return {"ok": True, "unreachable": reachability_audit(STATES[bid].building)}


@app.post("/buildings/{bid}/location")
async def location(bid: str, body: LocationIn):
    st = state(bid)
    if body.node not in st.building.nodes:
        raise HTTPException(400, "unknown node")
    now = time.time()
    p = st.people.get(body.user_id)
    moved = p is None or p["node"] != body.node
    status = "SAFE" if st.building.nodes[body.node].type == "exit" else (p["status"] if p else "ACTIVE")
    st.people[body.user_id] = {"user_id": body.user_id, "node": body.node, "floor": body.floor,
                               "profile": body.profile, "status": status, "updated": now,
                               "last_move": now if moved else p["last_move"]}
    db.save_location(bid, body.user_id, body.node, body.floor, body.profile, status)
    if moved:
        st.recompute()
        if status == "SAFE":
            await broadcast(st, Event(EventType.SAFE, bid, node_id=body.node, value={"user_id": body.user_id}))
        if st.alarm:
            await push_routes(st)
    return {"status": status, "route": st.routes.get(body.user_id)}


@app.post("/buildings/{bid}/trapped")
async def trapped(bid: str, body: UserIn):
    st = state(bid)
    if body.user_id not in st.people:
        raise HTTPException(404, "send a location first")
    st.people[body.user_id]["status"] = "TRAPPED"
    p = st.people[body.user_id]
    db.save_location(bid, body.user_id, p["node"], p["floor"], p["profile"], "TRAPPED")
    st.alert("critical", f"{body.user_id} TRAPPED in {st.building.nodes[p['node']].name}")
    await broadcast(st, Event(EventType.TRAPPED, bid, node_id=p["node"], value={"user_id": body.user_id}))
    return {"ok": True}


@app.get("/buildings/{bid}/route/{user_id}")
def route(bid: str, user_id: str):
    st = state(bid)
    if user_id in st.routes:
        return st.routes[user_id]
    p = st.people.get(user_id)
    if not p:
        raise HTTPException(404, "unknown user")
    return st.router.best_route(p["node"], p["profile"])


# ---------------------------------------------------------------- WebSocket (app + dashboard live events)
@app.websocket("/ws/{bid}")
async def ws(websocket: WebSocket, bid: str):
    st = STATES.get(bid)
    raw = websocket.query_params.get("user_id")
    uid = normalize_user_id(raw) if raw is not None else None      # no user_id = observer (no routes)
    refuse = st is None or (raw is not None and uid is None)       # unknown building / not a UUID
    if not refuse and uid is not None:
        refuse = sum(1 for u in st.sockets.values() if u == uid) >= MAX_SOCKETS_PER_USER
    if refuse:
        await websocket.close(code=1008)       # refused before the handshake completes
        return
    await websocket.accept()
    st.sockets[websocket] = uid
    try:
        while True:
            await websocket.receive_text()     # keep-alive; clients only listen
    except WebSocketDisconnect:
        pass
    finally:
        st.sockets.pop(websocket, None)
