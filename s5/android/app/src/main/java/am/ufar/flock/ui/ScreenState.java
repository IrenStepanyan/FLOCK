package am.ufar.flock.ui;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything the screen shows, as one immutable object (Presentation Model pattern).
 * Java decides WHAT to show; the HTML page only draws it. This keeps the page "dumb"
 * and lets us unit-test the screen logic without a WebView.
 */
public final class ScreenState {
    private final ScreenMode mode;
    private final boolean online;
    private final String buildingName;
    private final String zoneName;
    private final Integer floor;
    private final boolean wheelchair;
    private final boolean trappedSent;
    private final Guidance guidance;                 // only in GUIDE mode
    private final Map<Integer, String> demoZones;    // only filled in demo mode (manual zone picker)

    private ScreenState(Builder b) {
        mode = b.mode;
        online = b.online;
        buildingName = b.buildingName;
        zoneName = b.zoneName;
        floor = b.floor;
        wheelchair = b.wheelchair;
        trappedSent = b.trappedSent;
        guidance = b.guidance;
        demoZones = Collections.unmodifiableMap(new LinkedHashMap<>(b.demoZones));
    }

    public static Builder builder(ScreenMode mode) { return new Builder(mode); }

    public ScreenMode mode() { return mode; }

    public Guidance guidance() { return guidance; }

    public boolean isAlarm() {
        return mode == ScreenMode.LOCATING || mode == ScreenMode.GUIDE
                || mode == ScreenMode.NO_ROUTE || mode == ScreenMode.AT_EXIT;
    }

    /** JSON for the page. Text is sent as data, never as HTML (the page uses textContent). */
    public String toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("mode", mode.name());
            o.put("alarm", isAlarm());
            o.put("online", online);
            o.put("building", buildingName == null ? JSONObject.NULL : buildingName);
            o.put("zone", zoneName == null ? JSONObject.NULL : zoneName);
            o.put("floor", floor == null ? JSONObject.NULL : floor);
            o.put("wheelchair", wheelchair);
            o.put("trappedSent", trappedSent);
            if (guidance != null) {
                JSONObject g = new JSONObject();
                g.put("next", guidance.nextName());
                g.put("metres", guidance.metres());
                g.put("exit", guidance.exitName());
                g.put("eta", guidance.etaSeconds());
                g.put("angle", Math.round(guidance.arrowDegrees()));
                o.put("guidance", g);
            }
            JSONArray zones = new JSONArray();
            for (Map.Entry<Integer, String> z : demoZones.entrySet()) {
                zones.put(new JSONObject().put("id", z.getKey()).put("name", z.getValue()));
            }
            o.put("demoZones", zones);
            return o.toString();
        } catch (JSONException e) {
            throw new IllegalStateException("cannot serialise screen state", e);   // cannot happen with valid fields
        }
    }

    /** Builder with validation: an inconsistent state cannot be built. */
    public static final class Builder {
        private final ScreenMode mode;
        private boolean online;
        private String buildingName;
        private String zoneName;
        private Integer floor;
        private boolean wheelchair;
        private boolean trappedSent;
        private Guidance guidance;
        private final Map<Integer, String> demoZones = new LinkedHashMap<>();

        private Builder(ScreenMode mode) {
            if (mode == null) throw new IllegalArgumentException("mode is required");
            this.mode = mode;
        }

        public Builder online(boolean v) { online = v; return this; }
        public Builder building(String name) { buildingName = name; return this; }
        public Builder zone(String name, Integer floorNumber) { zoneName = name; floor = floorNumber; return this; }
        public Builder wheelchair(boolean v) { wheelchair = v; return this; }
        public Builder trappedSent(boolean v) { trappedSent = v; return this; }
        public Builder guidance(Guidance g) { guidance = g; return this; }

        public Builder demoZones(Map<Integer, String> zones) {
            demoZones.clear();
            if (zones != null) demoZones.putAll(zones);
            return this;
        }

        public ScreenState build() {
            if ((mode == ScreenMode.GUIDE) != (guidance != null)) {
                throw new IllegalStateException("guidance is required in GUIDE mode and only there");
            }
            if (mode != ScreenMode.SEARCHING_BUILDING && buildingName == null) {
                throw new IllegalStateException("building name is required once a building is known");
            }
            return new ScreenState(this);
        }
    }

    /** For tests and debugging: zone ids offered by the demo picker, in display order. */
    List<Integer> demoZoneIds() { return new ArrayList<>(demoZones.keySet()); }
}