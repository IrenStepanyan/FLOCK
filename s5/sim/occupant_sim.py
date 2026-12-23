"""Virtual occupants: they report locations to the backend and walk their assigned
routes during an alarm. A few get stuck on purpose, to test the rescue panel.

Run from s5/:   python -m sim.occupant_sim office_tower --people 40 --stuck 2
"""
import argparse
import pathlib
import random
import time
import uuid

import requests

from flock_core.building import Building

SPEEDUP = 4.0   # walking is 4x faster than real time, so the demo stays short


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("building", nargs="?", default="office_tower")
    ap.add_argument("--people", type=int, default=40)
    ap.add_argument("--stuck", type=int, default=2)
    ap.add_argument("--wheelchair", type=int, default=2)
    ap.add_argument("--api", default="http://localhost:8000")
    a = ap.parse_args()

    b = Building.load(pathlib.Path(__file__).resolve().parents[1] / "buildings" / f"{a.building}.json")
    url = f"{a.api}/buildings/{a.building}"
    rooms = [n for n, x in b.nodes.items() if x.type not in ("exit", "stairs")]

    def report(p):
        res = requests.post(f"{url}/location", timeout=5, json={
            "user_id": p["user_id"], "node": p["node"],
            "floor": b.nodes[p["node"]].floor, "profile": p["profile"]})
        res.raise_for_status()   # stop with a clear error if the server refuses
        return res.json()

    people = []
    for i in range(a.people):
        people.append({
            "user_id": str(uuid.uuid4()),   # the backend accepts only UUIDs
            "name": f"sim-{i:02d}",         # short label for the console
            "node": random.choice(rooms),
            "profile": "wheelchair" if i < a.wheelchair else "standard",
            "stuck": i >= a.people - a.stuck,
            "next_at": 0.0,
            "safe": False})
    for p in people:
        report(p)
    print(f"{a.people} people placed ({a.stuck} will get stuck). Waiting for alarm...")

    while True:
        if not requests.get(f"{url}/state", timeout=5).json()["alarm"]:
            time.sleep(1)
            continue
        now = time.time()
        for p in people:
            if p["safe"] or p["stuck"] or now < p["next_at"]:
                continue
            r = requests.get(f"{url}/route/{p['user_id']}", timeout=5)
            if r.status_code != 200 or not r.json() or not r.json().get("path"):
                continue
            path = r.json()["path"]
            if len(path) < 2:
                continue
            nxt = path[1]
            walk_s = b.adj[p["node"]][nxt] / (1.34 if p["profile"] == "standard" else 0.9) / SPEEDUP
            p["next_at"] = now + walk_s
            p["node"] = nxt
            if report(p)["status"] == "SAFE":
                p["safe"] = True
                print(f"{p['name']} SAFE at {b.nodes[nxt].name}")
        if all(p["safe"] or p["stuck"] for p in people):
            print("everyone who can move is out; stuck people should now be on the rescue panel")
            break
        time.sleep(0.2)


if __name__ == "__main__":
    main()
