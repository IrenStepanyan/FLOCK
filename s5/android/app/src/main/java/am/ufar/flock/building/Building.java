package am.ufar.flock.building;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import am.ufar.flock.positioning.BeaconId;

/**
 * The static floor plan as a weighted, undirected graph (immutable).
 * Created only by {@link BuildingParser}, so an instance is always complete and validated.
 * Adjacency list -> O(1) neighbour lookup for the routing algorithm.
 */
public final class Building {
    private final String id;
    private final String name;
    private final String beaconUuid;
    private final Map<Integer, Node> nodes;
    private final Map<Integer, Map<Integer, Double>> adjacency;   // node -> (neighbour -> metres)
    private final Map<BeaconId, Integer> beaconToNode;
    private final List<Integer> exits;

    Building(String id, String name, String beaconUuid, Map<Integer, Node> nodes,
             Map<Integer, Map<Integer, Double>> adjacency, Map<BeaconId, Integer> beaconToNode) {
        this.id = id;
        this.name = name;
        this.beaconUuid = beaconUuid;
        this.nodes = Collections.unmodifiableMap(nodes);
        this.adjacency = Collections.unmodifiableMap(adjacency);
        this.beaconToNode = Collections.unmodifiableMap(beaconToNode);
        List<Integer> ex = new ArrayList<>();
        for (Node n : nodes.values()) if (n.isExit()) ex.add(n.id());
        Collections.sort(ex);
        this.exits = Collections.unmodifiableList(ex);
    }

    public String id() { return id; }

    public String name() { return name; }

    /** Lower-case beacon UUID of this building. */
    public String beaconUuid() { return beaconUuid; }

    public boolean hasNode(int nodeId) { return nodes.containsKey(nodeId); }

    /** @throws IllegalArgumentException for an unknown node (programming error, not bad input) */
    public Node node(int nodeId) {
        Node n = nodes.get(nodeId);
        if (n == null) throw new IllegalArgumentException("unknown node " + nodeId);
        return n;
    }

    public Collection<Node> nodes() { return nodes.values(); }

    /** Neighbours of a node with corridor lengths in metres (read-only view). */
    public Map<Integer, Double> neighbours(int nodeId) {
        Map<Integer, Double> m = adjacency.get(nodeId);
        if (m == null) throw new IllegalArgumentException("unknown node " + nodeId);
        return m;
    }

    /** Length of the edge u-v in metres, or empty if u and v are not connected. */
    public Optional<Double> length(int u, int v) {
        Map<Integer, Double> m = adjacency.get(u);
        return m == null ? Optional.empty() : Optional.ofNullable(m.get(v));
    }

    public List<Integer> exits() { return exits; }

    /** Which graph node a beacon is mounted at. */
    public Optional<Integer> nodeForBeacon(BeaconId beacon) {
        return Optional.ofNullable(beaconToNode.get(beacon));
    }
}