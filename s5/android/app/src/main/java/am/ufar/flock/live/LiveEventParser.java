package am.ufar.flock.live;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Optional;

import am.ufar.flock.data.RouteAssignment;

/**
 * Turns one WebSocket message into a {@link LiveEvent}, or nothing.
 *
 * <p>Untrusted input: oversized, malformed, out-of-range or unknown messages are ignored (empty),
 * never thrown — one bad message must not stop the live stream during an emergency.
 * Routes addressed to other phones are dropped as well (privacy + correctness).
 */
public final class LiveEventParser {
    static final int MAX_MESSAGE_CHARS = 64_000;
    private static final int MAX_NODE_ID = 0xFFFF;

    private final String myUserId;
    private final String buildingId;

    public LiveEventParser(String buildingId, String myUserId) {
        if (buildingId == null || myUserId == null) throw new IllegalArgumentException("null argument");
        this.buildingId = buildingId;
        this.myUserId = myUserId;
    }

    public Optional<LiveEvent> parse(String message) {
        if (message == null || message.length() > MAX_MESSAGE_CHARS) return Optional.empty();
        try {
            JSONObject e = new JSONObject(message);
            if (!buildingId.equals(e.optString("building_id", ""))) return Optional.empty();   // other building
            JSONObject value = e.optJSONObject("value");
            switch (e.optString("type", "")) {
                case "ALARM_RAISED":
                    return Optional.of(h -> h.onAlarm(true));
                case "ALARM_CLEARED":
                    return Optional.of(h -> h.onAlarm(false));
                case "ZONE_STATE":
                    return zoneRisk(e, value);
                case "LAYOUT_CHANGE":
                    return layout(e, value);
                case "ROUTE_UPDATE":
                    return route(value);
                default:
                    return Optional.empty();                 // SENSOR_READING, ALERT, SAFE, ... not for phones
            }
        } catch (JSONException ex) {                 // separate blocks: checked on Android,
            return Optional.empty();                    // unchecked in desktop org.json
        } catch (RuntimeException ex) {
            return Optional.empty();
        }
    }

    private static Optional<LiveEvent> zoneRisk(JSONObject e, JSONObject value) throws JSONException {
        if (value == null) return Optional.empty();
        int node = nodeId(e.getDouble("node_id"));
        double risk = value.getDouble("risk");
        if (node < 0 || !(risk >= 0 && risk <= 1)) return Optional.empty();
        return Optional.of(h -> h.onZoneRisk(node, risk));
    }

    private static Optional<LiveEvent> layout(JSONObject e, JSONObject value) throws JSONException {
        if (value == null) return Optional.empty();
        String action = value.optString("action", "");
        if (action.equals("close_edge") || action.equals("open_edge")) {
            JSONArray edge = e.optJSONArray("edge");
            if (edge == null || edge.length() != 2) return Optional.empty();
            int u = nodeId(edge.getInt(0)), v = nodeId(edge.getInt(1));
            if (u < 0 || v < 0) return Optional.empty();
            boolean open = action.equals("open_edge");
            return Optional.of(h -> h.onDoorChanged(u, v, open));
        }
        if (action.equals("block_exit") || action.equals("open_exit")) {
            int exit = nodeId(e.getDouble("node_id"));
            if (exit < 0) return Optional.empty();
            boolean open = action.equals("open_exit");
            return Optional.of(h -> h.onExitChanged(exit, open));
        }
        return Optional.empty();
    }

    private Optional<LiveEvent> route(JSONObject value) {
        if (value == null || !myUserId.equals(value.optString("user_id", ""))) return Optional.empty();
        Optional<RouteAssignment> r = RouteAssignment.fromJson(value);
        if (!r.isPresent()) return Optional.empty();
        RouteAssignment route = r.get();
        return Optional.of(h -> h.onRoute(route));
    }

    /** Whole number in 0..65535, otherwise -1. */
    private static int nodeId(double d) {
        return (d == Math.rint(d) && d >= 0 && d <= MAX_NODE_ID) ? (int) d : -1;
    }
}