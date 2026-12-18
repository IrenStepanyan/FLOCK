"""Convert the S4 hardcoded floor plans (algorithm/building*.py) into S5 building JSON files.

Usage:  python s5/tools/convert_s4.py
"""
import importlib.util
import json
import pathlib

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "s5" / "buildings"

AREA_M2 = {"room": 30, "corridor": 40, "stairs": 15, "exit": 10}   # rough defaults, editable per node
EXIT_FLOW = {"ground": 1.5, "via_stairs": 1.0}                      # persons / second


def node_type(name: str, is_exit: bool) -> str:
    if is_exit:
        return "exit"
    n = name.lower()
    if "stairs" in n:
        return "stairs"
    if any(k in n for k in ("hall", "corridor", "lobby", "atrium", "spine")):
        return "corridor"
    return "room"


def convert(module_file: str, building_id: str, floor: int):
    spec = importlib.util.spec_from_file_location("b", ROOT / "algorithm" / module_file)
    b = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(b)

    types = {nid: node_type(r.name, r.is_exit) for nid, r in b.NODES.items()}
    nodes = []
    for nid, r in b.NODES.items():
        t = types[nid]
        node = {"id": nid, "name": r.name, "type": t, "x": r.x, "y": r.y,
                "floor": floor, "area_m2": AREA_M2[t]}
        if t == "exit":
            # exits reached through stairs are slower
            via_stairs = any(types[v] == "stairs" for u, v in b.EDGES_RAW if u == nid) or \
                         any(types[u] == "stairs" for u, v in b.EDGES_RAW if v == nid)
            node["exit_flow_pps"] = EXIT_FLOW["via_stairs" if via_stairs else "ground"]
        nodes.append(node)

    data = {
        "building_id": building_id,
        "name": b.BUILDING_NAME,
        "version": 1,
        "meters_per_px": 0.1,                       # S4 convention: pixels / 10 = metres
        "beacon_uuid": "f10c0000-0000-4000-8000-0000000000%02d" % floor,
        "nodes": nodes,
        "edges": [{"u": u, "v": v} for u, v in b.EDGES_RAW],   # length computed from coordinates
        # one beacon per node; major = floor, minor = node id (re-map when real beacons are placed)
        "beacons": [{"major": floor, "minor": n["id"], "node": n["id"]} for n in nodes],
    }
    path = OUT / f"{building_id}.json"
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False))
    print("wrote", path.relative_to(ROOT))


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    convert("building.py", "office_tower", 3)
    convert("building2.py", "medical_center", 2)
