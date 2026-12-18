"""Benchmark: nearest-exit (S4) vs capacity-aware (S5) evacuation, with and without a fire.

Usage:  python s5/tools/benchmark.py [building_id]
"""
import pathlib
import random
import statistics
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))
from flock_core.building import Building
from flock_core.routing import Router, assign_exits, evacuation_time

BID = sys.argv[1] if len(sys.argv) > 1 else "office_tower"
PATH = pathlib.Path(__file__).resolve().parents[1] / "buildings" / f"{BID}.json"


def run(n_people, fire_node=None, seed=0):
    b = Building.load(PATH)
    rnd = random.Random(seed)
    rooms = [n for n, x in b.nodes.items() if x.type != "exit"]
    occ = [(f"u{i}", rnd.choice(rooms), "wheelchair" if rnd.random() < 0.05 else "standard")
           for i in range(n_people)]
    for _, n, _ in occ:
        b.occupancy[n] = b.occupancy.get(n, 0) + 1
    if fire_node is not None:
        b.set_risk(fire_node, 1.0)
    t0 = time.perf_counter()
    router = Router(b)
    smart_routes = assign_exits(router, occ, True)
    compute_ms = (time.perf_counter() - t0) * 1000
    naive = evacuation_time(router, occ, assign_exits(router, occ, False))
    smart = evacuation_time(router, occ, smart_routes)
    return naive["total_s"], smart["total_s"], compute_ms


if __name__ == "__main__":
    print(f"building: {BID}")
    print(f"{'people':>6} {'fire':>5} {'nearest-exit s':>15} {'capacity-aware s':>17} {'gain %':>7} {'compute ms':>11}")
    for n in (50, 100, 200, 400):
        for fire in (None, 0):
            rows = [run(n, fire, s) for s in range(20)]
            nv = statistics.mean(r[0] for r in rows)
            sm = statistics.mean(r[1] for r in rows)
            ms = statistics.mean(r[2] for r in rows)
            print(f"{n:>6} {('yes' if fire is not None else 'no'):>5} {nv:>15.1f} {sm:>17.1f} "
                  f"{100 * (nv - sm) / nv:>7.1f} {ms:>11.2f}")
