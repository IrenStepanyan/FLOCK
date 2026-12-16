package am.ufar.flock.building;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.regex.Pattern;

import am.ufar.flock.positioning.BeaconId;

/**
 * Turns building JSON (from the server or the offline cache) into a validated {@link BuildingSnapshot}.
 *
 * <p>The input comes from the network, so it is treated as untrusted: sizes are limited, every number
 * is range-checked, every reference must point to an existing node, and anything unexpected is rejected
 * with a {@link BuildingFormatException} (fail fast) instead of being guessed or silently fixed.
 * Unknown extra fields are ignored, so newer servers stay compatible.
 */
public final class BuildingParser {

    // ---- limits (protect memory/CPU against oversized or hostile input)
    static final int MAX_JSON_CHARS = 1_000_000;
    static final int MAX_NODES = 10_000;
    static final int MAX_EDGES = 50_000;
    static final int MAX_BEACONS = 10_000;
    static final int MAX_NAME_LENGTH = 100;
    static final double MAX_COORDINATE = 1_000_000;
    static final double MAX_EDGE_METRES = 1_000;
    static final int MIN_FLOOR = -10;
    static final int MAX_FLOOR = 200;
    static final int MAX_NODE_ID = 0xFFFF;            // node ids double as beacon "minor" values

    private static final Pattern BUILDING_ID = Pattern.compile("[a-z0-9_-]{1,64}");
    private static final Pattern UUID = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private BuildingParser() {}   // static utility

    public static BuildingSnapshot parse(String json) throws BuildingFormatException {
        if (json == null || json.isEmpty()) throw new BuildingFormatException("empty building data");
        if (json.length() > MAX_JSON_CHARS) throw new BuildingFormatException("building data too large");
        try {
            JSONObject root = new JSONObject(json);
            Building building = parsePlan(root);
            HazardState hazards = new HazardState(building);
            JSONObject live = root.optJSONObject("live");
            if (live != null) parseLive(live, building, hazards);
            return new BuildingSnapshot(building, hazards);
        } catch (JSONException e) {
            throw new BuildingFormatException("invalid JSON: " + e.getMessage(), e);
        }
    }

    //plan

    private static Building parsePlan(JSONObject root) throws JSONException, BuildingFormatException {
        String id = root.getString("building_id");
        if (!BUILDING_ID.matcher(id).matches()) throw new BuildingFormatException("invalid building_id");
        String name = requireName(root.getString("name"));
        String uuid = root.getString("beacon_uuid").toLowerCase();
        if (!UUID.matcher(uuid).matches()) throw new BuildingFormatException("invalid beacon_uuid");
        double scale = root.optDouble("meters_per_px", 1.0);
        if (!(scale > 0 && scale <= 10)) throw new BuildingFormatException("meters_per_px must be in (0, 10]");

        Map<Integer, Node> nodes = parseNodes(root.getJSONArray("nodes"));
        Map<Integer, Map<Integer, Double>> adjacency = parseEdges(root.getJSONArray("edges"), nodes, scale);
        Map<BeaconId, Integer> beacons = parseBeacons(root.optJSONArray("beacons"), nodes);

        boolean hasExit = false;
        for (Node n : nodes.values()) hasExit |= n.isExit();
        if (!hasExit) throw new BuildingFormatException("building has no exit");

        return new Building(id, name, uuid, nodes, adjacency, beacons);
    }

    private static Map<Integer, Node> parseNodes(JSONArray arr) throws JSONException, BuildingFormatException {
        if (arr.length() == 0 || arr.length() > MAX_NODES) throw new BuildingFormatException("node count out of range");
        Map<Integer, Node> nodes = new HashMap<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject n = arr.getJSONObject(i);
            int id = requireInt(n, "id", 0, MAX_NODE_ID);
            if (nodes.containsKey(id)) throw new BuildingFormatException("duplicate node id " + id);
            Node node = new Node(id,
                    requireName(n.getString("name")),
                    NodeType.fromJson(n.getString("type")),
                    requireCoordinate(n, "x"),
                    requireCoordinate(n, "y"),
                    n.has("floor") ? requireInt(n, "floor", MIN_FLOOR, MAX_FLOOR) : 0);
            nodes.put(id, node);
        }
        return nodes;
    }

    private static Map<Integer, Map<Integer, Double>> parseEdges(JSONArray arr, Map<Integer, Node> nodes, double scale)
            throws JSONException, BuildingFormatException {
        if (arr.length() > MAX_EDGES) throw new BuildingFormatException("too many edges");
        Map<Integer, Map<Integer, Double>> adj = new HashMap<>();
        for (Integer id : nodes.keySet()) adj.put(id, new HashMap<>());
        for (int i = 0; i < arr.length(); i++) {
            JSONObject e = arr.getJSONObject(i);
            int u = requireInt(e, "u", 0, MAX_NODE_ID);
            int v = requireInt(e, "v", 0, MAX_NODE_ID);
            Node a = nodes.get(u), b = nodes.get(v);
            if (a == null || b == null) throw new BuildingFormatException("edge " + u + "-" + v + " uses unknown node");
            if (u == v) throw new BuildingFormatException("self-loop at node " + u);
            if (adj.get(u).containsKey(v)) throw new BuildingFormatException("duplicate edge " + u + "-" + v);
            double metres = e.has("length_m")
                    ? e.getDouble("length_m")
                    : Math.round(Math.hypot(a.x() - b.x(), a.y() - b.y()) * scale * 10) / 10.0;
            if (!(metres > 0 && metres <= MAX_EDGE_METRES)) {
                throw new BuildingFormatException("edge " + u + "-" + v + " length out of range");
            }
            adj.get(u).put(v, metres);
            adj.get(v).put(u, metres);
        }
        // freeze inner maps so Building is fully immutable
        Map<Integer, Map<Integer, Double>> frozen = new HashMap<>();
        for (Map.Entry<Integer, Map<Integer, Double>> en : adj.entrySet()) {
            frozen.put(en.getKey(), Collections.unmodifiableMap(en.getValue()));
        }
        return frozen;
    }

    private static Map<BeaconId, Integer> parseBeacons(JSONArray arr, Map<Integer, Node> nodes)
            throws JSONException, BuildingFormatException {
        Map<BeaconId, Integer> beacons = new HashMap<>();
        if (arr == null) return beacons;
        if (arr.length() > MAX_BEACONS) throw new BuildingFormatException("too many beacons");
        for (int i = 0; i < arr.length(); i++) {
            JSONObject b = arr.getJSONObject(i);
            BeaconId id = BeaconId.of(requireInt(b, "major", 0, 0xFFFF), requireInt(b, "minor", 0, 0xFFFF));
            int node = requireInt(b, "node", 0, MAX_NODE_ID);
            if (!nodes.containsKey(node)) throw new BuildingFormatException("beacon " + id + " points to unknown node");
            if (beacons.put(id, node) != null) throw new BuildingFormatException("duplicate beacon " + id);
        }
        return beacons;
    }

    // live hazards

    private static void parseLive(JSONObject live, Building building, HazardState hazards)
            throws JSONException, BuildingFormatException {
        try {
            hazards.setAlarm(live.optBoolean("alarm", false));
            JSONObject risk = live.optJSONObject("risk");
            if (risk != null) {
                for (Iterator<String> it = risk.keys(); it.hasNext(); ) {
                    String key = it.next();
                    hazards.setRisk(Integer.parseInt(key), risk.getDouble(key));
                }
            }
            JSONArray closed = live.optJSONArray("closed_edges");
            if (closed != null) {
                for (int i = 0; i < closed.length(); i++) {
                    JSONArray pair = closed.getJSONArray(i);
                    hazards.closeEdge(pair.getInt(0), pair.getInt(1));
                }
            }
            JSONArray blocked = live.optJSONArray("blocked_exits");
            if (blocked != null) {
                for (int i = 0; i < blocked.length(); i++) hazards.blockExit(blocked.getInt(i));
            }
        } catch (IllegalArgumentException e) {      // includes NumberFormatException
            throw new BuildingFormatException("invalid live state: " + e.getMessage(), e);
        }
    }

    // field validators

    /** Integer field that must be a whole number within [min, max] (no silent truncation of 3.7 -> 3). */
    private static int requireInt(JSONObject o, String key, int min, int max) throws JSONException, BuildingFormatException {
        double d = o.getDouble(key);
        if (d != Math.rint(d) || d < min || d > max) {
            throw new BuildingFormatException(key + " must be a whole number in [" + min + ", " + max + "]");
        }
        return (int) d;
    }

    private static double requireCoordinate(JSONObject o, String key) throws JSONException, BuildingFormatException {
        double d = o.getDouble(key);
        if (Double.isNaN(d) || Math.abs(d) > MAX_COORDINATE) throw new BuildingFormatException(key + " out of range");
        return d;
    }

    private static String requireName(String raw) throws BuildingFormatException {
        String name = raw.trim();
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) throw new BuildingFormatException("invalid name length");
        for (int i = 0; i < name.length(); i++) {
            if (Character.isISOControl(name.charAt(i))) throw new BuildingFormatException("control character in name");
        }
        return name;
    }
}