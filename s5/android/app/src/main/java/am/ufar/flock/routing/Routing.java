package am.ufar.flock.routing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

import am.ufar.flock.building.Building;
import am.ufar.flock.building.HazardState;
import am.ufar.flock.building.Node;
import am.ufar.flock.building.NodeType;

/**
 * Offline evacuation routing on the phone: Java port of flock_core/routing.py (algorithm by Lusine),
 * adapted to the app's {@link Building} / {@link HazardState} model.
 *
 * <p>Rules (same as the server):
 * <ul>
 *   <li>Cost is time in seconds: length / walking speed + {@value #RISK_PENALTY_S} s x risk of the zone entered.</li>
 *   <li>Zones with risk &ge; {@value #FIRE_THRESHOLD} are fire: a person may START there, never walk INTO one.</li>
 *   <li>Wheelchair users never enter stairs and walk slower.</li>
 *   <li>Closed doors (edges) and blocked exits are skipped.</li>
 * </ul>
 * There is no crowd/capacity term offline: the phone does not know where other people are
 * (that is what the server's route adds when it is reachable).
 *
 * <p>Dijkstra with a binary heap and lazy deletion: O((V + E) log V). The first exit taken from the
 * heap is the fastest reachable one, so the search stops there.
 */
public final class Routing {
    public static final double FIRE_THRESHOLD = 0.8;
    public static final double RISK_PENALTY_S = 60.0;
    public static final double WALK_SPEED_MPS = 1.34;
    public static final double WHEELCHAIR_SPEED_MPS = 0.9;

    private Routing() {}

    /** Fastest safe route from {@code start} to an open exit, or empty if there is no safe path. */
    public static Optional<EvacRoute> bestRoute(Building building, HazardState hazards, int start, boolean wheelchair) {
        if (building == null || hazards == null) throw new IllegalArgumentException("building and hazards are required");
        if (!building.hasNode(start)) throw new IllegalArgumentException("unknown start node " + start);
        double speed = wheelchair ? WHEELCHAIR_SPEED_MPS : WALK_SPEED_MPS;

        Map<Integer, Double> dist = new HashMap<>();
        Map<Integer, Integer> parent = new HashMap<>();
        Set<Integer> settled = new HashSet<>();
        PriorityQueue<Entry> heap = new PriorityQueue<>();
        dist.put(start, 0.0);
        heap.add(new Entry(start, 0.0));

        while (!heap.isEmpty()) {
            Entry top = heap.poll();
            int u = top.node;
            if (!settled.add(u)) continue;                         // stale heap entry
            if (isOpenExit(building, hazards, u)) {
                return Optional.of(new EvacRoute(u, pathTo(u, parent), top.cost));
            }
            for (Map.Entry<Integer, Double> e : building.neighbours(u).entrySet()) {
                int v = e.getKey();
                if (settled.contains(v) || !hazards.isEdgeOpen(u, v) || !canEnter(building, hazards, v, wheelchair)) {
                    continue;
                }
                double cost = top.cost + e.getValue() / speed + RISK_PENALTY_S * hazards.risk(v);
                if (cost < dist.getOrDefault(v, Double.POSITIVE_INFINITY)) {
                    dist.put(v, cost);
                    parent.put(v, u);
                    heap.add(new Entry(v, cost));
                }
            }
        }
        return Optional.empty();
    }

    /** An exit is a destination only if it is not blocked and not on fire (same rule as the server). */
    private static boolean isOpenExit(Building b, HazardState h, int node) {
        return b.node(node).isExit() && !h.isExitBlocked(node) && h.risk(node) < FIRE_THRESHOLD;
    }

    /** May a person walk INTO this node? (The start node is never checked: you can always leave it.) */
    private static boolean canEnter(Building b, HazardState h, int node, boolean wheelchair) {
        Node n = b.node(node);
        if (h.risk(node) >= FIRE_THRESHOLD) return false;
        if (wheelchair && n.type() == NodeType.STAIRS) return false;
        return !(n.isExit() && h.isExitBlocked(node));
    }

    private static List<Integer> pathTo(int node, Map<Integer, Integer> parent) {
        List<Integer> path = new ArrayList<>();
        for (Integer x = node; x != null; x = parent.get(x)) path.add(x);
        Collections.reverse(path);
        return path;
    }

    private static final class Entry implements Comparable<Entry> {
        final int node;
        final double cost;

        Entry(int node, double cost) { this.node = node; this.cost = cost; }

        @Override public int compareTo(Entry o) {          // ties -> lower node id: deterministic
            int c = Double.compare(cost, o.cost);
            return c != 0 ? c : Integer.compare(node, o.node);
        }
    }
}