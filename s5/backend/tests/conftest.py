"""Run from the s5/ folder:   pytest -q backend/tests      (needs Luso's flock_core + buildings)"""
import pathlib
import sys

import pytest
from fastapi.testclient import TestClient

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[2]))     # s5/

from backend import main                                                 # noqa: E402

BID = "office_tower"
ALICE = "11111111-2222-4333-8444-555555555555"
BOB = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"


@pytest.fixture
def client():
    # fresh state for every test (STATES is module-global)
    for bid, st in list(main.STATES.items()):
        main.STATES[bid] = main.State(main.BUILDINGS_DIR / f"{bid}.json")
    with TestClient(main.app) as c:
        yield c


def loc(c, user=ALICE, node=0, **extra):
    return c.post(f"/buildings/{BID}/location", json={"user_id": user, "node": node, "floor": 3, **extra})
