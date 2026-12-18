package am.ufar.flock.building;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The live, changing part of a building: alarm flag, risk per zone, locked doors, blocked exits.
 * Every change is validated against the plan. Not thread-safe: use from the main thread only.
 */
public final class HazardState {
    private final Building building;
    private final Map<Integer, Double> risk = new HashMap<>();
    private final Set<Long> closedEdges = new HashSet<>();     // key = min << 32 | max
    private final Set<Integer> blockedExits = new HashSet<>();
    private boolean alarm;

    public HazardState(Building building) {
        if (building == null) throw new IllegalArgumentException("building is required");
        this.building = building;
    }

    //queries

    public boolean isAlarm() { return alarm; }

    /** Risk of a zone in [0, 1]; 0 if unknown. */
    public double risk(int nodeId) {
        Double r = risk.get(nodeId);
        return r == null ? 0.0 : r;
    }

    public boolean isEdgeOpen(int u, int v) { return !closedEdges.contains(edgeKey(u, v)); }

    public boolean isExitBlocked(int nodeId) { return blockedExits.contains(nodeId); }

    public Map<Integer, Double> risks() { return Collections.unmodifiableMap(risk); }

    //changes (validated)

    public void setAlarm(boolean on) { alarm = on; }

    /** @throws IllegalArgumentException for an unknown node or a risk outside [0, 1] */
    public void setRisk(int nodeId, double value) {
        requireNode(nodeId);
        if (!(value >= 0 && value <= 1)) throw new IllegalArgumentException("risk must be in [0, 1]: " + value);
        if (value == 0) risk.remove(nodeId); else risk.put(nodeId, value);
    }

    public void closeEdge(int u, int v) { closedEdges.add(requireEdge(u, v)); }

    public void openEdge(int u, int v) { closedEdges.remove(requireEdge(u, v)); }

    public void blockExit(int nodeId) {
        if (!building.node(nodeId).isExit()) throw new IllegalArgumentException(nodeId + " is not an exit");
        blockedExits.add(nodeId);
    }

    public void openExit(int nodeId) { blockedExits.remove(nodeId); }

    //helpers

    /** Both directions of an undirected edge map to the same 64-bit key: O(1), no strings. */
    static long edgeKey(int u, int v) {
        int a = Math.min(u, v), b = Math.max(u, v);
        return ((long) a << 32) | (b & 0xFFFFFFFFL);
    }

    private void requireNode(int nodeId) {
        if (!building.hasNode(nodeId)) throw new IllegalArgumentException("unknown node " + nodeId);
    }

    private long requireEdge(int u, int v) {
        if (!building.length(u, v).isPresent()) throw new IllegalArgumentException("no edge " + u + "-" + v);
        return edgeKey(u, v);
    }
}