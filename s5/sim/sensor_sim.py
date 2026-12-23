"""Smoke/heat sensor simulator: one virtual sensor per zone, publishes every 2 s over MQTT.

Run from s5/:   python -m sim.sensor_sim office_tower
Commands:       fire 8    smoke 3    clear 8    clear all    quit
"""
import pathlib
import random
import sys
import threading
import time

import paho.mqtt.client as mqtt

from flock_core.building import Building
from flock_core.events import Event, EventType

RAMP_S = 8   # a hazard reaches full strength in about 8 s


def main(bid: str, host: str = "localhost"):
    b = Building.load(pathlib.Path(__file__).resolve().parents[1] / "buildings" / f"{bid}.json")
    target: dict[int, str] = {}        # zone -> "fire" or "smoke"
    started: dict[int, float] = {}
    c = mqtt.Client(mqtt.CallbackAPIVersion.VERSION2, client_id=f"flock-sensors-{bid}")
    c.connect(host, 1883)
    c.loop_start()

    def reading(n: int) -> dict:
        noise = random.uniform(-0.02, 0.02)
        if n not in target:
            return {"smoke": max(0.0, 0.02 + noise), "temp_c": 21 + random.uniform(-0.5, 0.5)}
        k = min(1.0, (time.time() - started[n]) / RAMP_S)   # grows from 0 to 1
        if target[n] == "fire":
            return {"smoke": round(0.9 * k + noise, 3), "temp_c": round(21 + 70 * k, 1)}
        return {"smoke": round(0.45 * k + noise, 3), "temp_c": 24.0}

    def loop():
        while True:
            for n in b.nodes:
                e = Event(EventType.SENSOR_READING, bid, node_id=n, value=reading(n), source="sensor-sim")
                c.publish(e.topic(), e.to_json())
            time.sleep(2)

    threading.Thread(target=loop, daemon=True).start()
    print("zones:", ", ".join(f"{n}={x.name}" for n, x in b.nodes.items()))
    while True:
        cmd = input("> ").split()
        if not cmd:
            continue
        if cmd[0] == "quit":
            break
        if cmd[0] in ("fire", "smoke") and len(cmd) == 2:
            n = int(cmd[1])
            target[n] = cmd[0]
            started[n] = time.time()
            print(f"{cmd[0]} started in {b.nodes[n].name}")
        elif cmd[0] == "clear" and len(cmd) == 2:   # a bare "clear" is ignored
            if cmd[1] == "all":
                target.clear()
            else:
                target.pop(int(cmd[1]), None)
            print("cleared")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "office_tower")
