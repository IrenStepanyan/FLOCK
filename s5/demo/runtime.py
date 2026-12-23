"""FLOCK web demo runtime (runs inside the browser with Pyodide).

It runs the project's real code, unchanged:
  * backend/main.py      - Iren's server logic (alarm, routes per person, rescue flags, privacy rule)
  * sim/rules.py         - Madlen's fire/smoke rule engine
  * flock_core/          - Lusine's building model and capacity-aware routing
Only the transport is replaced: HTTP calls become direct calls to the backend's handler functions,
and WebSocket connections become BrowserSocket objects that hand each event to JavaScript.
"""
import json
import random
import time
import uuid

from backend import main, rescue
from flock_core.building import Building
from flock_core.events import Event, EventType
from flock_core.routing import Router, PROFILES
from sim.rules import compute_risks
from sim.sensor_sim import RAMP_S

SPEEDUP = 4.0          # same as sim/occupant_sim.py: virtual people walk 4x faster than real time
SENSOR_PERIOD_S = 2.0  # same as sim/sensor_sim.py


class BrowserSocket:
    """Stands in for one WebSocket connection; the backend calls send_text() as usual."""

    def __init__(self, deliver):
        self._deliver = deliver

    async def send_text(self, text: str):
        self._deliver(text)


# HTTP API -> backend handlers
def _seg(path):
    return [s for s in path.split("?")[0].split("/") if s]


async def api(method: str, path: str, body: str = "") -> str:
    """Same paths as the real server. Returns {"status": int, "body": any} as JSON."""
    try:
        data = json.loads(body) if body else {}
        s = _seg(path)
        if method == "GET" and s == ["buildings"]:
            out = main.list_buildings()
        elif method == "GET" and len(s) == 2 and s[0] == "buildings":
            out = main.building_file(s[1])
        elif method == "GET" and len(s) == 3 and s[2] == "state":
            out = main.get_state(s[1])
        elif method == "POST" and s[2:] == ["alarm"]:
            out = await main.raise_alarm(s[1], main.AlarmIn(**data))
        elif method == "POST" and s[2:] == ["alarm", "clear"]:
            out = await main.clear_alarm(s[1])
        elif method == "POST" and s[2:] == ["layout"]:
            out = await main.layout_change(s[1], main.LayoutIn(**data))
        elif method == "POST" and s[2:] == ["location"]:
            out = await main.location(s[1], main.LocationIn(**data))
        elif method == "POST" and s[2:] == ["trapped"]:
            out = await main.trapped(s[1], main.UserIn(**data))
        elif method == "GET" and len(s) == 4 and s[2] == "route":
            out = main.route(s[1], s[3])
        else:
            return json.dumps({"status": 404, "body": {"detail": "not found"}})
        return json.dumps({"status": 200, "body": out})
    except main.HTTPException as ex:
        return json.dumps({"status": ex.status_code, "body": {"detail": ex.detail}})
    except (ValueError, TypeError) as ex:
        return json.dumps({"status": 422, "body": {"detail": str(ex)}})


def connect(bid: str, user_id, deliver) -> object:
    """Opens a 'WebSocket' like the app does (user_id) or the dashboard does (None)."""
    st = main.STATES[bid]
    uid = main.normalize_user_id(user_id) if user_id else None
    sock = BrowserSocket(deliver)
    st.sockets[sock] = uid
    return sock


def disconnect(bid: str, sock):
    main.STATES[bid].sockets.pop(sock, None)


# simulated sensors (Madlen's model)
class Sensors:
    """One virtual smoke/heat sensor per zone, same ramp as sim/sensor_sim.py,
    fed through the real rule engine (sim/rules.compute_risks) into the backend."""

    def __init__(self, bid: str):
        self.bid = bid
        self.target: dict[int, str] = {}
        self.started: dict[int, float] = {}
        self.last: dict[int, tuple] = {}
        self.next_at = 0.0

    def start(self, node: int, kind: str):
        self.target[node] = kind
        self.started[node] = time.time()

    def clear(self):
        self.target.clear()

    def reading(self, n: int) -> dict:
        noise = random.uniform(-0.02, 0.02)
        if n not in self.target:
            return {"smoke": max(0.0, 0.02 + noise), "temp_c": 21 + random.uniform(-0.5, 0.5)}
        k = min(1.0, (time.time() - self.started[n]) / RAMP_S)
        if self.target[n] == "fire":
            return {"smoke": round(0.9 * k + noise, 3), "temp_c": round(21 + 70 * k, 1)}
        return {"smoke": round(0.45 * k + noise, 3), "temp_c": 24.0}

    async def tick(self, now: float):
        if now < self.next_at:
            return
        self.next_at = now + SENSOR_PERIOD_S
        b = main.STATES[self.bid].building
        new = compute_risks(b.adj, {n: self.reading(n) for n in b.nodes})
        for n, (state, risk) in new.items():
            if self.last.get(n) != (state, risk):
                await main.apply(Event(EventType.ZONE_STATE, self.bid, node_id=n,
                                       value={"state": state, "risk": risk}, source="rules"))
        self.last = new


# virtual occupants (Madlen's model)
class Occupants:
    """Same behaviour as sim/occupant_sim.py: report locations, walk the assigned route during
    an alarm, a few get stuck on purpose so the rescue panel has something to show."""

    def __init__(self, bid: str):
        self.bid = bid
        self.people: list[dict] = []

    async def spawn(self, count: int, stuck: int, wheelchair: int):
        b = main.STATES[self.bid].building
        rooms = [n for n, x in b.nodes.items() if x.type not in ("exit", "stairs")]
        for i in range(count):
            p = {"user_id": str(uuid.uuid4()), "node": random.choice(rooms),
                 "profile": "wheelchair" if i < wheelchair else "standard",
                 "stuck": i >= count - stuck, "next_at": 0.0, "safe": False}
            self.people.append(p)
            await self._report(p)

    async def _report(self, p) -> dict:
        b = main.STATES[self.bid].building
        return await main.location(self.bid, main.LocationIn(
            user_id=p["user_id"], node=p["node"], floor=b.nodes[p["node"]].floor, profile=p["profile"]))

    def clear(self):
        self.people.clear()

    async def tick(self, now: float):
        st = main.STATES[self.bid]
        if not st.alarm:
            return
        for p in self.people:
            if p["safe"] or p["stuck"] or now < p["next_at"]:
                continue
            r = st.routes.get(p["user_id"])
            if not r or not r.get("path") or len(r["path"]) < 2:
                continue
            nxt = r["path"][1]
            speed = PROFILES[p["profile"]].free_speed
            p["next_at"] = now + st.building.adj[p["node"]][nxt] / speed / SPEEDUP
            p["node"] = nxt
            if (await self._report(p))["status"] == "SAFE":
                p["safe"] = True


# the phone's own offline model (Meri's app logic)
class PhoneModel:
    """What the Android app keeps on the phone: its own copy of the map, updated by live events,
    used to check server routes (RouteAssignment.isUsable) and to route offline (Routing.bestRoute)."""

    FIRE = 0.8

    def __init__(self, bid: str):
        self.b = Building.load(main.BUILDINGS_DIR / f"{bid}.json")

    def on_event(self, text: str):
        e = json.loads(text)
        v = e.get("value") or {}
        if e["type"] == "ZONE_STATE":
            self.b.set_risk(e["node_id"], float(v.get("risk", 0)))
        elif e["type"] == "LAYOUT_CHANGE":
            a = v.get("action")
            if a == "close_edge":
                self.b.close_edge(*e["edge"])
            elif a == "open_edge":
                self.b.open_edge(*e["edge"])
            elif a == "block_exit":
                self.b.blocked_exits.add(e["node_id"])
            elif a == "open_exit":
                self.b.blocked_exits.discard(e["node_id"])

    def is_usable(self, route_json: str, start: int) -> bool:
        r = json.loads(route_json)
        path = r.get("path") or []
        if not path or path[0] != start or path[-1] != r.get("exit"):
            return False
        for u, v in zip(path, path[1:]):
            if v not in self.b.adj.get(u, {}) or not self.b.edge_open(u, v):
                return False
            if self.b.risk.get(v, 0.0) >= self.FIRE:
                return False
        ex = r["exit"]
        return self.b.nodes[ex].type == "exit" and ex not in self.b.blocked_exits

    def local_route(self, start: int, profile: str) -> str:
        self.b.occupancy = {}                 # the phone does not know where others are
        router = Router(self.b)
        router.recompute()
        return json.dumps(router.best_route(start, profile))

    def nodes(self) -> str:
        return json.dumps([{"id": n.id, "name": n.name, "type": n.type, "x": n.x, "y": n.y, "floor": n.floor}
                           for n in self.b.nodes.values()])

    def length(self, u: int, v: int) -> float:
        return float(self.b.adj[u][v])


# demo world
class World:
    def __init__(self):
        self.sensors = {bid: Sensors(bid) for bid in main.STATES}
        self.occupants = {bid: Occupants(bid) for bid in main.STATES}

    async def tick(self):
        now = time.time()
        for bid in main.STATES:
            await self.sensors[bid].tick(now)
            await self.occupants[bid].tick(now)
            main.STATES[bid].flags = rescue.evaluate(main.STATES[bid], now)


world = World()