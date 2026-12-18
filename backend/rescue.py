"""Detection of people left behind -> rescuer panel."""
import os

OVERDUE_S = float(os.getenv("OVERDUE_S", 90))        # not safe this long after the alarm
STILL_IN_DANGER_S = float(os.getenv("STILL_S", 20))  # no movement this long inside a risky zone
DANGER_RISK = 0.5


def evaluate(state, now: float) -> list[dict]:
    flags = []
    if not state.alarm:
        return flags
    for p in state.people.values():
        if p["status"] == "SAFE":
            continue
        node = p["node"]
        risk = state.building.risk.get(node, 0.0)
        if p["status"] == "TRAPPED":
            reason = "pressed I'm trapped"
        elif risk >= DANGER_RISK and now - p["last_move"] >= STILL_IN_DANGER_S:
            reason = f"no movement for {int(now - p['last_move'])} s in a danger zone"
        elif now - state.alarm_at >= OVERDUE_S:
            reason = f"not safe {int(now - state.alarm_at)} s after alarm"
        else:
            continue
        flags.append({"user_id": p["user_id"], "node": node,
                      "zone": state.building.nodes[node].name, "floor": p["floor"],
                      "profile": p["profile"], "reason": reason,
                      "last_seen_s": int(now - p["updated"])})
    order = {"pressed I'm trapped": 0}
    return sorted(flags, key=lambda f: order.get(f["reason"], 1))
