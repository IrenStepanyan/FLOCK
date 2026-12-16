package am.ufar.flock.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import org.json.JSONObject;
import org.junit.Test;

public class ScreenStateTest {

    private static Guidance guidance() { return new Guidance("Stairs West", 12, "EXIT West", 25, 270); }

    @Test public void guideStateSerialisesEverythingThePageNeeds() throws Exception {
        JSONObject o = new JSONObject(ScreenState.builder(ScreenMode.GUIDE)
                .online(true).building("Office").zone("Spine Hall", 3).guidance(guidance()).build().toJson());
        assertEquals("GUIDE", o.getString("mode"));
        assertTrue(o.getBoolean("alarm"));
        assertEquals("Spine Hall", o.getString("zone"));
        assertEquals(3, o.getInt("floor"));
        JSONObject g = o.getJSONObject("guidance");
        assertEquals("Stairs West", g.getString("next"));
        assertEquals(12, g.getInt("metres"));
        assertEquals(270, g.getInt("angle"));
    }

    @Test public void alarmFlagFollowsMode() {
        assertFalse(ScreenState.builder(ScreenMode.IDLE).building("Office").build().isAlarm());
        assertFalse(ScreenState.builder(ScreenMode.SEARCHING_BUILDING).build().isAlarm());
        assertTrue(ScreenState.builder(ScreenMode.NO_ROUTE).building("Office").build().isAlarm());
    }

    @Test public void textIsSentAsDataNotMarkup() throws Exception {
        String evil = "<img src=x onerror=alert(1)>\"'</script>";
        String json = ScreenState.builder(ScreenMode.IDLE).building(evil).build().toJson();
        assertEquals(evil, new JSONObject(json).getString("building"));   // round-trips exactly, as plain data
    }

    @Test public void inconsistentStatesCannotBeBuilt() {
        assertThrows(IllegalStateException.class,
                () -> ScreenState.builder(ScreenMode.GUIDE).building("Office").build());               // no guidance
        assertThrows(IllegalStateException.class,
                () -> ScreenState.builder(ScreenMode.IDLE).building("Office").guidance(guidance()).build());
        assertThrows(IllegalStateException.class, () -> ScreenState.builder(ScreenMode.IDLE).build()); // no building
        assertThrows(IllegalArgumentException.class, () -> ScreenState.builder(null));
    }

    @Test public void demoZonesKeepOrderAndAreCopied() {
        Map<Integer, String> zones = new LinkedHashMap<>();
        zones.put(8, "Spine Hall");
        zones.put(10, "Office 201");
        ScreenState s = ScreenState.builder(ScreenMode.IDLE).building("Office").demoZones(zones).build();
        zones.put(99, "added later");                         // must not leak into the built state
        assertEquals(Arrays.asList(8, 10), s.demoZoneIds());
    }
}