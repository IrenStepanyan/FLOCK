import pathlib
import random
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

from flock_core.building import Building
from flock_core.routing import Router, assign_exits, evacuation_time, reachability_audit
from flock_core.events import Event, EventType

B = pathlib.Path(__file__).resolve().parents[1] / "buildings"


def office():
    return Building.load(B / "office_tower.json")


def test_matches_s4_shortest_path_when_empty():
    b = office()
    r = Router(b).best_route(0)                      # Main Lobby
    assert r["exit"] == 13 and r["path"] == [0, 13]  # EXIT North, as in S4


def test_fire_zone_is_avoided():
    b = office()
    b.set_risk(0, 1.0)                               # fire in Main Lobby
    route = Router(b).best_route(2)                  # West Corridor
    assert 0 not in route["path"]


def test_person_inside_fire_can_still_leave():
    b = office()
    b.set_risk(8, 1.0)                               # fire in Spine Hall
    assert Router(b).best_route(8) is not None


def test_wheelchair_avoids_stairs():
    b = office()
    route = Router(b).best_route(10, "wheelchair")   # Office 201, next to Stairs West
    assert all(b.nodes[n].type != "stairs" for n in route["path"])


def test_capacity_aware_beats_nearest_exit():
    b = office()
    random.seed(1)
    occ = [(f"u{i}", random.choice([0, 1, 2, 7]), "standard") for i in range(120)]  # crowd near North exit
    for _, n, _ in occ:
        b.occupancy[n] = b.occupancy.get(n, 0) + 1
    router = Router(b)
    naive = evacuation_time(router, occ, assign_exits(router, occ, capacity_aware=False))
    smart = evacuation_time(router, occ, assign_exits(router, occ, capacity_aware=True))
    assert smart["total_s"] < naive["total_s"]


def test_locked_door_detected():
    b = office()
    assert reachability_audit(b) == []
    b.close_edge(10, 11)                             # Office 201 - Stairs West
    b.close_edge(8, 10)                              # Spine Hall - Office 201
    assert reachability_audit(b) == [10]


def test_event_roundtrip():
    e = Event(EventType.LAYOUT_CHANGE, "office_tower", edge=(8, 10), value={"action": "close_edge"})
    assert Event.from_json(e.to_json()) == e
    assert e.topic() == "flock/office_tower/LAYOUT_CHANGE"
