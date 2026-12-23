import pytest

from conftest import ALICE, BID, BOB, loc

BAD_IDS = ["phone-123", "sim-00", "", "../admin", ALICE + "\n", "{" + ALICE + "}", "urn:uuid:" + ALICE,
           ALICE.replace("-", ""), ALICE[:-1], ALICE + "0", "g" * 8 + ALICE[8:], 12345, None, True,
           '<img src=x onerror=alert(1)>']


@pytest.mark.parametrize("bad", BAD_IDS)
def test_location_rejects_non_uuid(client, bad):
    assert loc(client, user=bad).status_code == 422


@pytest.mark.parametrize("bad", BAD_IDS)
def test_trapped_rejects_non_uuid(client, bad):
    assert client.post(f"/buildings/{BID}/trapped", json={"user_id": bad}).status_code == 422


def test_nothing_is_stored_for_rejected_ids(client):
    loc(client, user='<img src=x onerror=alert(1)>')
    assert client.get(f"/buildings/{BID}/state").json()["counts"] == {"ACTIVE": 0, "SAFE": 0, "TRAPPED": 0}


@pytest.mark.parametrize("profile", ["standard", "wheelchair"])
def test_known_profiles_ok(client, profile):
    assert loc(client, profile=profile).status_code == 200


@pytest.mark.parametrize("bad", ["admin", "Standard", "WHEELCHAIR", "", "standard\n", None, 1, True])
def test_unknown_profile_rejected_on_both_endpoints(client, bad):
    assert loc(client, profile=bad).status_code == 422
    assert client.post(f"/buildings/{BID}/trapped", json={"user_id": ALICE, "profile": bad}).status_code == 422


def test_missing_profile_defaults_to_standard_and_old_behaviour_is_unchanged(client):
    r = loc(client)
    assert r.status_code == 200 and r.json() == {"status": "ACTIVE", "route": None}
    assert client.post(f"/buildings/{BID}/trapped", json={"user_id": ALICE}).json() == {"ok": True}
    assert loc(client, node=999).status_code == 400                      # unchanged: unknown node
    assert client.post(f"/buildings/{BID}/trapped", json={"user_id": BOB}).status_code == 404   # unchanged


def test_uppercase_uuid_is_normalised(client):
    loc(client, user=ALICE.upper())
    loc(client, user=ALICE)                                              # same person, not two
    assert client.get(f"/buildings/{BID}/state").json()["counts"]["ACTIVE"] == 1
