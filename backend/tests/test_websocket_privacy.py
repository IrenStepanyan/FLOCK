"""Change 1: a ROUTE_UPDATE reaches only the phone it belongs to."""
import json

import pytest
from starlette.websockets import WebSocketDisconnect

from conftest import ALICE, BID, BOB, loc


def drain(ws):
    """Everything up to the ALARM_CLEARED sentinel (it is sent after all routes, per-socket order is kept)."""
    seen = []
    while True:
        e = json.loads(ws.receive_text())
        seen.append(e)
        if e["type"] == "ALARM_CLEARED":
            return seen


def test_each_phone_gets_only_its_own_route(client):
    loc(client, ALICE, node=0)                       # Main Lobby
    loc(client, BOB, node=8)                         # Spine Hall
    with client.websocket_connect(f"/ws/{BID}?user_id={ALICE}") as a, \
         client.websocket_connect(f"/ws/{BID}?user_id={BOB}") as b, \
         client.websocket_connect(f"/ws/{BID}") as observer:
        client.post(f"/buildings/{BID}/alarm", json={"reason": "fire"})
        client.post(f"/buildings/{BID}/alarm/clear")
        sa, sb, so = drain(a), drain(b), drain(observer)

    routes = lambda ev: [e for e in ev if e["type"] == "ROUTE_UPDATE"]
    assert {e["value"]["user_id"] for e in routes(sa)} == {ALICE}
    assert {e["value"]["user_id"] for e in routes(sb)} == {BOB}
    assert routes(so) == []                                       # observer: never a personal route
    assert routes(sa)[0]["value"]["path"][0] == 0 and routes(sb)[0]["value"]["path"][0] == 8
    assert set(routes(sa)[0]["value"]) >= {"user_id", "exit", "path", "eta_s"}      # format unchanged
    for seen in (sa, sb, so):                                     # building-wide events still go to all
        assert [e["type"] for e in seen if e["type"].startswith("ALARM")] == ["ALARM_RAISED", "ALARM_CLEARED"]


def test_all_sockets_of_one_user_get_the_route(client):
    loc(client, ALICE, node=0)
    with client.websocket_connect(f"/ws/{BID}?user_id={ALICE}") as a1, \
         client.websocket_connect(f"/ws/{BID}?user_id={ALICE.upper()}") as a2:
        client.post(f"/buildings/{BID}/alarm", json={})
        client.post(f"/buildings/{BID}/alarm/clear")
        for ws in (a1, a2):
            assert any(e["type"] == "ROUTE_UPDATE" for e in drain(ws))


@pytest.mark.parametrize("bad", ["phone-1", "", ALICE + "x", ALICE.replace("-", ""), "../" + ALICE])
def test_invalid_user_id_refused_at_handshake(client, bad):
    with pytest.raises(WebSocketDisconnect):
        with client.websocket_connect(f"/ws/{BID}?user_id={bad}"):
            pass


def test_unknown_building_refused(client):
    with pytest.raises(WebSocketDisconnect):
        with client.websocket_connect(f"/ws/nope?user_id={ALICE}"):
            pass


def test_socket_limit_per_user(client):
    from backend.main import MAX_SOCKETS_PER_USER
    cms = [client.websocket_connect(f"/ws/{BID}?user_id={ALICE}") for _ in range(MAX_SOCKETS_PER_USER)]
    for cm in cms:
        cm.__enter__()
    try:
        with pytest.raises(WebSocketDisconnect):
            with client.websocket_connect(f"/ws/{BID}?user_id={ALICE}"):
                pass
    finally:
        for cm in cms:
            cm.__exit__(None, None, None)


def test_closed_sockets_are_forgotten(client):
    from backend import main
    with client.websocket_connect(f"/ws/{BID}?user_id={ALICE}"):
        assert len(main.STATES[BID].sockets) == 1
    assert len(main.STATES[BID].sockets) == 0
