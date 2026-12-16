package am.ufar.flock.live;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.Test;

import am.ufar.flock.data.RouteAssignment;

public class LiveEventParserTest {
    private static final String ME = "11111111-2222-4333-8444-555555555555";
    private static final String OTHER = "99999999-2222-4333-8444-555555555555";

    private final LiveEventParser parser = new LiveEventParser("office_tower", ME);

    /** Records which handler method an event called. */
    private static final class Recorder implements LiveEventHandler {
        final List<String> calls = new ArrayList<>();
        @Override public void onAlarm(boolean raised) { calls.add("alarm=" + raised); }
        @Override public void onZoneRisk(int node, double risk) { calls.add("risk " + node + "=" + risk); }
        @Override public void onDoorChanged(int u, int v, boolean open) { calls.add("door " + u + "-" + v + " open=" + open); }
        @Override public void onExitChanged(int exit, boolean open) { calls.add("exit " + exit + " open=" + open); }
        @Override public void onRoute(RouteAssignment r) { calls.add("route " + r.path() + " -> " + r.exit()); }
    }

    private List<String> dispatch(String json) {
        Recorder r = new Recorder();
        parser.parse(json).ifPresent(e -> e.dispatch(r));
        return r.calls;
    }

    private static String event(String type, String extra) {
        return "{\"type\":\"" + type + "\",\"building_id\":\"office_tower\"" + extra + "}";
    }

    @Test public void parsesEveryEventTypeThePhoneUses() {
        assertEquals(Arrays.asList("alarm=true"), dispatch(event("ALARM_RAISED", "")));
        assertEquals(Arrays.asList("alarm=false"), dispatch(event("ALARM_CLEARED", "")));
        assertEquals(Arrays.asList("risk 8=1.0"),
                dispatch(event("ZONE_STATE", ",\"node_id\":8,\"value\":{\"state\":\"FIRE\",\"risk\":1.0}")));
        assertEquals(Arrays.asList("door 8-10 open=false"),
                dispatch(event("LAYOUT_CHANGE", ",\"edge\":[8,10],\"value\":{\"action\":\"close_edge\"}")));
        assertEquals(Arrays.asList("exit 13 open=false"),
                dispatch(event("LAYOUT_CHANGE", ",\"node_id\":13,\"value\":{\"action\":\"block_exit\"}")));
        assertEquals(Arrays.asList("route [8, 9, 13] -> 13"), dispatch(event("ROUTE_UPDATE",
                ",\"value\":{\"user_id\":\"" + ME + "\",\"path\":[8,9,13],\"exit\":13,\"eta_s\":21.5}")));
    }

    @Test public void dropsRoutesOfOtherPhones() {
        assertEquals(0, dispatch(event("ROUTE_UPDATE",
                ",\"value\":{\"user_id\":\"" + OTHER + "\",\"path\":[8,13],\"exit\":13,\"eta_s\":5}")).size());
    }

    @Test public void dropsEventsOfOtherBuildings() {
        assertFalse(parser.parse("{\"type\":\"ALARM_RAISED\",\"building_id\":\"medical_center\"}").isPresent());
    }

    @Test public void ignoresMalformedOrHostileMessages() {
        List<String> bad = Arrays.asList(
                null, "", "{broken", "[]",
                event("UNKNOWN", ""),
                event("SENSOR_READING", ",\"node_id\":1,\"value\":{\"smoke\":0.9}"),          // not for phones
                event("ZONE_STATE", ",\"node_id\":8,\"value\":{\"risk\":7}"),                // risk > 1
                event("ZONE_STATE", ",\"node_id\":-3,\"value\":{\"risk\":0.5}"),             // bad node
                event("ZONE_STATE", ",\"node_id\":8.5,\"value\":{\"risk\":0.5}"),            // not whole
                event("LAYOUT_CHANGE", ",\"edge\":[8],\"value\":{\"action\":\"close_edge\"}"),
                event("LAYOUT_CHANGE", ",\"value\":{\"action\":\"rm -rf\"}"),
                event("ROUTE_UPDATE", ",\"value\":{\"user_id\":\"" + ME + "\",\"path\":[8,9],\"exit\":13,\"eta_s\":5}"));
        for (String msg : bad) {
            Optional<LiveEvent> e = parser.parse(msg);
            assertFalse("should ignore: " + msg, e.isPresent());
        }
    }

    @Test public void ignoresOversizedMessages() {
        StringBuilder padding = new StringBuilder();
        while (padding.length() <= LiveEventParser.MAX_MESSAGE_CHARS) padding.append("xxxxxxxxxx");
        assertFalse(parser.parse(event("ALARM_RAISED", ",\"pad\":\"" + padding + "\"")).isPresent());
    }
}