"""Risk-, crowd- and capacity-aware evacuation routing (S5 extension of the S4 Dijkstra).

Edge cost is in SECONDS so that distance, crowding and danger share one unit:
    cost(u -> v) = length(u, v) / speed(density)  +  RISK_PENALTY_S * risk(v)
and zones with risk >= FIRE_THRESHOLD are removed from the graph (hard constraint).

Instead of one Dijkstra per person, we run one Dijkstra per EXIT on the reversed graph.
That gives every node's travel time to every exit at once: O(X * (V + E) log V) for all occupants.
"""
import heapq
import math
from dataclasses import dataclass

from .building import Building, FIRE_THRESHOLD

RISK_PENALTY_S = 60.0      # 1.0 risk costs one extra minute
RHO_MAX = 5.4              # persons/m2 at which walking stops (Weidmann, 1993)


@dataclass(frozen=True)
class Profile:
    name: str
    free_speed: float      # m/s
    can_use_stairs: bool


STANDARD = Profile("standard", 1.34, True)
WHEELCHAIR = Profile("wheelchair", 0.9, False)
PROFILES = {p.name: p for p in (STANDARD, WHEELCHAIR)}


def walking_speed(free_speed: float, density: float) -> float:
    """Weidmann speed-density relation; returns m/s."""
    if density <= 0:
        return free_speed
    if density >= RHO_MAX:
        return 0.1
    v = free_speed * (1 - math.exp(-1.913 * (1 / density - 1 / RHO_MAX)))
    return max(v, 0.1)


def passable(b: Building, n: int, p: Profile) -> bool:
    if b.risk.get(n, 0.0) >= FIRE_THRESHOLD:
        return False
    if not p.can_use_stairs and b.nodes[n].type == "stairs":
        return False
    if b.nodes[n].type == "exit" and n in b.blocked_exits:
        return False
    return True


def step_cost(b: Building, u: int, v: int, p: Profile) -> float:
    rho = (b.density(u) + b.density(v)) / 2
    return b.adj[u][v] / walking_speed(p.free_speed, rho) + RISK_PENALTY_S * b.risk.get(v, 0.0)


def exit_tree(b: Building, exit_id: int, p: Profile):
    """Reverse Dijkstra from one exit. Returns (time_s, next_hop) for every node that can reach it."""
    time_s = {exit_id: 0.0}
    next_hop = {exit_id: None}
    if not passable(b, exit_id, p):
        return {}, {}
    pq = [(0.0, exit_id)]
    done = set()
    while pq:
        t, x = heapq.heappop(pq)
        if x in done:
            continue
        done.add(x)
        # a person may START in a dangerous zone, but nobody may walk THROUGH one
        if x != exit_id and not passable(b, x, p):
            continue
        for y in b.adj[x]:
            if not b.edge_open(x, y) or y in done:
                continue
            nt = t + step_cost(b, y, x, p)         # person walks y -> x
            if nt < time_s.get(y, math.inf):
                time_s[y] = nt
                next_hop[y] = x
                heapq.heappush(pq, (nt, y))
    return time_s, next_hop


class Router:
    """Computes all exit trees once per state change; answers route queries instantly."""

    def __init__(self, building: Building):
        self.b = building
        self.trees = {}
        self.recompute()

    def recompute(self):
        self.trees = {(p.name, e): exit_tree(self.b, e, p)
                      for p in PROFILES.values() for e in self.b.exits}

    def time_to(self, node: int, exit_id: int, profile: str = "standard") -> float:
        return self.trees[(profile, exit_id)][0].get(node, math.inf)

    def path(self, node: int, exit_id: int, profile: str = "standard") -> list[int] | None:
        times, nxt = self.trees[(profile, exit_id)]
        if node not in times:
            return None
        out = [node]
        while nxt[out[-1]] is not None:
            out.append(nxt[out[-1]])
        return out

    def best_route(self, node: int, profile: str = "standard"):
        """Nearest-exit route (used by the app offline and for a single person)."""
        best = min(self.b.exits, key=lambda e: self.time_to(node, e, profile))
        t = self.time_to(node, best, profile)
        if math.isinf(t):
            return None
        return {"exit": best, "eta_s": round(t, 1), "path": self.path(node, best, profile)}


# ---------------- capacity-aware assignment ----------------

def assign_exits(router: Router, occupants: list[tuple[str, int, str]], capacity_aware: bool = True):
    """occupants: [(user_id, node, profile)].  Returns {user_id: route dict}.

    capacity_aware=False -> everyone takes the nearest exit (S4 behaviour, baseline).
    capacity_aware=True  -> greedy: people closest to safety choose first; each picks the exit
                            where they would be OUT soonest:  max(arrival, exit_free_at) + 1/flow.
                            (exit_free_at = when the queue at that exit clears)
    """
    b = router.b
    service = {e: 1 / max(b.nodes[e].exit_flow_pps, 0.1) for e in b.exits}
    free_at = {e: 0.0 for e in b.exits}
    order = sorted(occupants, key=lambda o: min(router.time_to(o[1], e, o[2]) for e in b.exits))
    result = {}
    for uid, node, prof in order:
        def score(e):
            t = router.time_to(node, e, prof)
            return max(t, free_at[e]) + service[e] if capacity_aware else t
        e = min(b.exits, key=score)
        t = router.time_to(node, e, prof)
        if math.isinf(t):
            result[uid] = None               # trapped: no safe path -> rescuer panel
            continue
        free_at[e] = max(t, free_at[e]) + service[e]
        result[uid] = {"exit": e, "eta_s": round(t, 1), "path": router.path(node, e, prof)}
    return result


def evacuation_time(router: Router, occupants, routes) -> dict:
    """Queue model at exits: person leaves at max(arrival, previous departure) + 1/flow."""
    b = router.b
    arrivals: dict[int, list[float]] = {}
    for uid, node, prof in occupants:
        r = routes.get(uid)
        if r:
            arrivals.setdefault(r["exit"], []).append(r["eta_s"])
    per_exit = {}
    for e, ts in arrivals.items():
        service = 1 / max(b.nodes[e].exit_flow_pps, 0.1)
        last = 0.0
        for t in sorted(ts):
            last = max(t, last) + service
        per_exit[e] = {"people": len(ts), "done_s": round(last, 1)}
    total = max((v["done_s"] for v in per_exit.values()), default=0.0)
    return {"total_s": total, "per_exit": per_exit,
            "no_route": sum(1 for o in occupants if routes.get(o[0]) is None)}


# ---------------- live building monitoring ----------------

def reachability_audit(b: Building) -> list[int]:
    """One multi-source search from all open exits over open edges (ignores fire risk:
    this checks the LAYOUT, e.g. after a door is locked). Returns rooms with no exit path."""
    seen = set(e for e in b.exits if e not in b.blocked_exits)
    stack = list(seen)
    while stack:
        x = stack.pop()
        for y in b.adj[x]:
            if y not in seen and b.edge_open(x, y):
                seen.add(y)
                stack.append(y)
    return sorted(n for n in b.nodes if n not in seen)
