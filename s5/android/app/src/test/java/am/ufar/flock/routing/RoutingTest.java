package am.ufar.flock.routing;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;

import am.ufar.flock.building.Building;
import am.ufar.flock.building.BuildingParser;
import am.ufar.flock.building.BuildingSnapshot;
import am.ufar.flock.building.HazardState;
import am.ufar.flock.building.TestBuildings;
import am.ufar.flock.data.RouteAssignment;

public class RoutingTest {
    // Room A(0) --10 m-- Hall(1) --5 m-- EXIT(2) ; Hall(1) --4 m-- Stairs(3) --3 m-- EXIT 2(4)
    private Building building;
    private HazardState hazards;

    @Before public void setUp() throws Exception {
        BuildingSnapshot s = BuildingParser.parse(TestBuildings.json());
        building = s.building();
        hazards = s.hazards();
    }

    private EvacRoute route(int start, boolean wheelchair) {
        return Routing.bestRoute(building, hazards, start, wheelchair).get();
    }

    @Test public void takesFastestExit() {
        EvacRoute r = route(0, false);
        assertEquals(Arrays.asList(0, 1, 2), r.path());
        assertEquals(2, r.exit());
        assertEquals(15 / Routing.WALK_SPEED_MPS, r.etaSeconds(), 1e-6);
    }

    @Test public void wheelchairIsSlower() {
        assertEquals(15 / Routing.WHEELCHAIR_SPEED_MPS, route(0, true).etaSeconds(), 1e-6);
    }

    @Test public void avoidsBlockedExitAndClosedDoor() {
        hazards.blockExit(2);
        assertEquals(Arrays.asList(0, 1, 3, 4), route(0, false).path());
        hazards.openExit(2);
        hazards.closeEdge(1, 2);
        assertEquals(Arrays.asList(0, 1, 3, 4), route(0, false).path());
    }

    @Test public void wheelchairNeverUsesStairs() {
        hazards.blockExit(2);
        assertFalse(Routing.bestRoute(building, hazards, 0, true).isPresent());
    }

    @Test public void neverWalksIntoFireButMayLeaveIt() {
        hazards.setRisk(1, 1.0);
        assertFalse(Routing.bestRoute(building, hazards, 0, false).isPresent());   // hall on fire
        assertEquals(Arrays.asList(1, 2), route(1, false).path());                 // standing in it: leave
    }

    @Test public void exitOnFireIsNotADestination() {
        hazards.setRisk(2, 0.9);
        assertEquals(4, route(0, false).exit());
    }

    @Test public void riskyZoneCostsTime() {
        hazards.setRisk(2, 0.5);                    // +30 s at EXIT -> the longer stairs route is faster
        assertEquals(4, route(0, false).exit());
    }

    @Test public void alreadyAtExit() {
        EvacRoute r = route(2, false);
        assertEquals(Arrays.asList(2), r.path());
        assertEquals(0, r.etaSeconds(), 1e-9);
    }

    @Test public void unknownStartIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> Routing.bestRoute(building, hazards, 99, false));
    }

    @Test public void localRoutePassesTheSameSafetyCheckAsServerRoutes() throws Exception {
        hazards.setRisk(2, 0.5);
        EvacRoute r = route(0, false);
        JSONObject json = new JSONObject().put("exit", r.exit()).put("path", new JSONArray(r.path()))
                .put("eta_s", r.etaSeconds());
        assertTrue(RouteAssignment.fromJson(json).get().isUsable(building, hazards, 0));
    }
}