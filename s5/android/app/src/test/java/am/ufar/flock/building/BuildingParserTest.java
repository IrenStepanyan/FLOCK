package am.ufar.flock.building;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

import am.ufar.flock.positioning.BeaconId;

public class BuildingParserTest {

    // ---------------------------------------------------------------- valid input

    @Test public void parsesPlan() throws Exception {
        Building b = BuildingParser.parse(TestBuildings.json()).building();
        assertEquals("test_tower", b.id());
        assertEquals("f10c0000-0000-4000-8000-000000000003", b.beaconUuid());   // normalised to lower case
        assertEquals(5, b.nodes().size());
        assertEquals(NodeType.STAIRS, b.node(3).type());
        assertEquals(Arrays.asList(2, 4), b.exits());
    }

    @Test public void computesEdgeLengthsInBothDirections() throws Exception {
        Building b = BuildingParser.parse(TestBuildings.json()).building();
        assertEquals(10.0, b.length(0, 1).get(), 1e-9);     // 100 px * 0.1 m/px
        assertEquals(10.0, b.length(1, 0).get(), 1e-9);
        assertFalse(b.length(0, 2).isPresent());            // not connected
        assertEquals(3, b.neighbours(1).size());
    }

    @Test public void mapsBeaconsToNodes() throws Exception {
        Building b = BuildingParser.parse(TestBuildings.json()).building();
        assertEquals(Integer.valueOf(1), b.nodeForBeacon(BeaconId.of(3, 1)).get());
        assertFalse(b.nodeForBeacon(BeaconId.of(3, 99)).isPresent());
    }

    @Test public void parsesLiveHazards() throws Exception {
        HazardState h = BuildingParser.parse(TestBuildings.json(
                "{\"alarm\":true,\"risk\":{\"1\":0.5},\"closed_edges\":[[3,1]],\"blocked_exits\":[4]}")).hazards();
        assertTrue(h.isAlarm());
        assertEquals(0.5, h.risk(1), 1e-9);
        assertEquals(0.0, h.risk(0), 1e-9);
        assertFalse(h.isEdgeOpen(1, 3));                    // either direction
        assertTrue(h.isExitBlocked(4));
    }

    @Test public void planIsImmutable() throws Exception {
        Building b = BuildingParser.parse(TestBuildings.json()).building();
        assertThrows(UnsupportedOperationException.class, () -> b.neighbours(1).put(0, 1.0));
        assertThrows(UnsupportedOperationException.class, () -> b.exits().add(0));
    }

    // ---------------------------------------------------------------- hostile / broken input

    private static void assertRejected(String json) {
        assertThrows(BuildingFormatException.class, () -> BuildingParser.parse(json));
    }

    private static String replace(String from, String to) {
        String base = TestBuildings.json();
        if (!base.contains(from)) throw new IllegalStateException("test setup: '" + from + "' not found");
        return base.replace(from, to);
    }

    @Test public void rejectsBrokenOrOversizedJson() {
        assertRejected(null);
        assertRejected("");
        assertRejected("{not json");
        StringBuilder huge = new StringBuilder();
        while (huge.length() <= BuildingParser.MAX_JSON_CHARS) huge.append("xxxxxxxxxx");
        assertRejected(huge.toString());
    }

    @Test public void rejectsEdgesToUnknownNodesSelfLoopsAndDuplicates() {
        assertRejected(replace("{\"u\":3,\"v\":4}", "{\"u\":3,\"v\":99}"));
        assertRejected(replace("{\"u\":3,\"v\":4}", "{\"u\":3,\"v\":3}"));
        assertRejected(replace("{\"u\":3,\"v\":4}", "{\"u\":3,\"v\":4},{\"u\":4,\"v\":3}"));
    }

    @Test public void rejectsBadFieldValues() {
        assertRejected(replace("\"type\":\"stairs\"", "\"type\":\"elevator\""));          // unknown type
        assertRejected(replace("\"id\":3,", "\"id\":3.7,"));                               // not whole number
        assertRejected(replace("\"id\":3,", "\"id\":-1,"));                                // out of range
        assertRejected(replace("\"name\":\"Hall\"", "\"name\":\"\""));                    // empty name
        assertRejected(replace("\"name\":\"Hall\"", "\"name\":\"Ha\\u0000ll\""));          // control char
        assertRejected(replace("\"meters_per_px\":0.1", "\"meters_per_px\":0"));
        assertRejected(replace("F10C0000-0000-4000-8000-000000000003", "not-a-uuid"));
        assertRejected(replace("\"building_id\":\"test_tower\"", "\"building_id\":\"../etc\""));
    }

    @Test public void rejectsBuildingWithoutExit() {
        assertRejected(replace("\"type\":\"exit\",\"x\":100", "\"type\":\"room\",\"x\":100")
                .replace("\"type\":\"exit\"", "\"type\":\"room\""));
    }

    @Test public void rejectsBadBeacons() {
        assertRejected(replace("{\"major\":3,\"minor\":1,\"node\":1}", "{\"major\":3,\"minor\":1,\"node\":42}"));
        assertRejected(replace("{\"major\":3,\"minor\":1,\"node\":1}", "{\"major\":3,\"minor\":0,\"node\":1}"));
    }

    @Test public void rejectsBadLiveState() {
        assertRejected(TestBuildings.json("{\"risk\":{\"1\":1.5}}"));          // risk > 1
        assertRejected(TestBuildings.json("{\"risk\":{\"99\":0.5}}"));         // unknown node
        assertRejected(TestBuildings.json("{\"risk\":{\"abc\":0.5}}"));        // not a number
        assertRejected(TestBuildings.json("{\"closed_edges\":[[0,2]]}"));      // no such edge
        assertRejected(TestBuildings.json("{\"blocked_exits\":[1]}"));         // not an exit
    }
}