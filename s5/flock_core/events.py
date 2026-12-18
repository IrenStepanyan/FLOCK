"""Shared event format — every component (MQTT, API, WebSocket, app) uses this shape.

MQTT topic:  flock/<building_id>/<type>      e.g. flock/office_tower/SENSOR_READING
"""
from dataclasses import dataclass, field, asdict
from enum import Enum
import json
import time


class EventType(str, Enum):
    SENSOR_READING = "SENSOR_READING"   # value: {"smoke": 0..1, "temp_c": float}          (Madlen -> rules)
    ZONE_STATE = "ZONE_STATE"           # value: {"state": "SAFE|SMOKE|FIRE", "risk": 0..1} (rules -> routing)
    LAYOUT_CHANGE = "LAYOUT_CHANGE"     # value: {"action": "close_edge|open_edge|block_exit|open_exit"}
    ALARM_RAISED = "ALARM_RAISED"       # value: {"reason": "fire|earthquake|other"}       (operator button)
    ALARM_CLEARED = "ALARM_CLEARED"
    LOCATION_UPDATE = "LOCATION_UPDATE" # value: {"user_id": str, "floor": int}            (app -> backend)
    TRAPPED = "TRAPPED"                 # value: {"user_id": str}                          (trapped button)
    SAFE = "SAFE"                       # value: {"user_id": str}                          (exit beacon reached)
    ROUTE_UPDATE = "ROUTE_UPDATE"       # value: {"user_id": str, "path": [node ids], "exit": id, "eta_s": float}
    ALERT = "ALERT"                     # value: {"level": "info|warning|critical", "message": str}


@dataclass
class Event:
    type: EventType
    building_id: str
    node_id: int | None = None
    edge: tuple[int, int] | None = None
    value: dict = field(default_factory=dict)
    source: str = "system"              # sensor-sim | app | operator | rules | routing ...
    ts: float = field(default_factory=time.time)

    def topic(self) -> str:
        return f"flock/{self.building_id}/{self.type.value}"

    def to_json(self) -> str:
        d = asdict(self)
        d["type"] = self.type.value
        return json.dumps(d)

    @staticmethod
    def from_json(s: str) -> "Event":
        d = json.loads(s)
        d["type"] = EventType(d["type"])
        if d.get("edge") is not None:
            d["edge"] = tuple(d["edge"])
        return Event(**d)
