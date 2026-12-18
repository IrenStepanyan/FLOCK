"""Building model: loads a building JSON file and holds its live state (hazards, closures, occupancy)."""
from dataclasses import dataclass, field
import json
import math
import pathlib

FIRE_THRESHOLD = 0.8          # risk >= this -> zone is impassable


@dataclass
class Node:
    id: int
    name: str
    type: str                 # room | corridor | stairs | exit
    x: float
    y: float
    floor: int
    area_m2: float
    exit_flow_pps: float = 0.0


@dataclass
class Building:
    building_id: str
    name: str
    nodes: dict[int, Node]
    adj: dict[int, dict[int, float]]          # adj[u][v] = length in metres
    beacon_uuid: str
    beacon_to_node: dict[tuple[int, int], int]
    version: int = 1
    # ---- live state ----
    risk: dict[int, float] = field(default_factory=dict)            # node -> 0..1
    closed_edges: set[tuple[int, int]] = field(default_factory=set)
    blocked_exits: set[int] = field(default_factory=set)
    occupancy: dict[int, int] = field(default_factory=dict)         # node -> people

    # ---------- loading ----------
    @staticmethod
    def load(path: str | pathlib.Path) -> "Building":
        d = json.loads(pathlib.Path(path).read_text(encoding="utf-8"))
        scale = d.get("meters_per_px", 1.0)
        nodes = {n["id"]: Node(n["id"], n["name"], n["type"], n["x"], n["y"], n.get("floor", 0),
                               n.get("area_m2", 30), n.get("exit_flow_pps", 0.0)) for n in d["nodes"]}
        adj: dict[int, dict[int, float]] = {nid: {} for nid in nodes}
        for e in d["edges"]:
            u, v = e["u"], e["v"]
            length = e.get("length_m") or round(math.dist((nodes[u].x, nodes[u].y),
                                                          (nodes[v].x, nodes[v].y)) * scale, 1)
            adj[u][v] = adj[v][u] = length
        beacons = {(b["major"], b["minor"]): b["node"] for b in d.get("beacons", [])}
        return Building(d["building_id"], d["name"], nodes, adj, d.get("beacon_uuid", ""),
                        beacons, d.get("version", 1))

    # ---------- queries ----------
    @property
    def exits(self) -> list[int]:
        return [n for n, node in self.nodes.items() if node.type == "exit"]

    def open_exits(self) -> list[int]:
        return [e for e in self.exits if e not in self.blocked_exits and self.risk.get(e, 0) < FIRE_THRESHOLD]

    def edge_open(self, u: int, v: int) -> bool:
        return (min(u, v), max(u, v)) not in self.closed_edges

    def density(self, n: int) -> float:
        """persons per m2 in a zone"""
        return self.occupancy.get(n, 0) / self.nodes[n].area_m2

    # ---------- state changes ----------
    def set_risk(self, node: int, risk: float):
        self.risk[node] = max(0.0, min(1.0, risk))

    def close_edge(self, u: int, v: int):
        self.closed_edges.add((min(u, v), max(u, v)))

    def open_edge(self, u: int, v: int):
        self.closed_edges.discard((min(u, v), max(u, v)))
