"""Rule engine: SENSOR_READING -> ZONE_STATE (SAFE / SMOKE / FIRE + risk score).

Run from s5/:   python -m sim.rules office_tower
"""
import pathlib
import sys

import paho.mqtt.client as mqtt

from flock_core.building import Building
from flock_core.events import Event, EventType

# Thresholds are kept here so they can be tuned in one place.
FIRE_SMOKE, FIRE_TEMP = 0.6, 60.0   # smoke >= 0.6 AND temperature >= 60 C -> FIRE
SMOKE_LEVEL = 0.3                   # smoke >= 0.3 -> SMOKE
SPREAD = 0.5                        # a neighbour gets half of the source risk (one step)


def classify(reading: dict) -> tuple[str, float]:
    """State and risk of one zone, from its own sensor."""
    smoke, temp = reading.get("smoke", 0.0), reading.get("temp_c", 20.0)
    if smoke >= FIRE_SMOKE and temp >= FIRE_TEMP:
        return "FIRE", 1.0
    if smoke >= SMOKE_LEVEL:
        return "SMOKE", round(min(0.7, smoke), 2)   # smoke alone never closes a zone
    return "SAFE", 0.0


def compute_risks(adj: dict[int, dict], readings: dict[int, dict]) -> dict[int, tuple[str, float]]:
    """Own risk first, then spread to direct neighbours (keep the larger value)."""
    own = {n: classify(r) for n, r in readings.items()}
    out = {n: own.get(n, ("SAFE", 0.0)) for n in adj}
    for n, (state, risk) in own.items():
        if risk <= 0:
            continue
        for m in adj[n]:
            spread = round(risk * SPREAD, 2)
            if spread > out[m][1]:
                out[m] = ("SMOKE" if spread >= SMOKE_LEVEL else "SAFE", spread)
    return out


def main(bid: str, host: str = "localhost"):
    b = Building.load(pathlib.Path(__file__).resolve().parents[1] / "buildings" / f"{bid}.json")
    readings: dict[int, dict] = {}
    last: dict[int, tuple[str, float]] = {}

    def on_message(client, userdata, msg):
        nonlocal last
        e = Event.from_json(msg.payload.decode())
        readings[e.node_id] = e.value
        new = compute_risks(b.adj, readings)
        for n, (st, risk) in new.items():
            if last.get(n) != (st, risk):   # publish only changes
                out = Event(EventType.ZONE_STATE, bid, node_id=n,
                            value={"state": st, "risk": risk}, source="rules")
                client.publish(out.topic(), out.to_json())
                if st != "SAFE":
                    print(f"{b.nodes[n].name:<20} {st:<5} risk={risk}")
        last = new

    c = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2, client_id=f"flock-rules-{bid}")
    c.on_message = on_message
    c.connect(host, 1883)
    c.subscribe(f"flock/{bid}/SENSOR_READING")
    print("rule engine running for", bid)
    c.loop_forever()


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "office_tower")
