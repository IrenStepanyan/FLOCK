package am.ufar.flock.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;

import am.ufar.flock.building.Building;
import am.ufar.flock.building.BuildingParser;
import am.ufar.flock.building.BuildingSnapshot;
import am.ufar.flock.building.HazardState;
import am.ufar.flock.building.TestBuildings;

public class RouteAssignmentTest {
    // test building: 0 Room A - 1 Hall - 2 EXIT ; 1 Hall - 3 Stairs - 4 EXIT 2
    private Building building;
    private HazardState hazards;

    @Before public void setUp() throws Exception {
        BuildingSnapshot s = BuildingParser.parse(TestBuildings.json());
        building = s.building();
        hazards = s.hazards();
    }

    private static RouteAssignment route(String json) throws Exception {
        return RouteAssignment.fromJson(new JSONObject(json)).get();
    }

    @Test public void parsesServerRoute() throws Exception {
        RouteAssignment r = route("{\"exit\":2,\"path\":[0,1,2],\"eta_s\":11.2}");
        assertEquals(2, r.exit());
        assertEquals(Arrays.asList(0, 1, 2), r.path());
        assertEquals(11.2, r.etaSeconds(), 1e-9);
    }

    @Test public void rejectsMalformedRoutes() throws Exception {
        assertFalse(RouteAssignment.fromJson(null).isPresent());
        assertFalse(RouteAssignment.fromJson(new JSONObject("{\"exit\":2,\"path\":[],\"eta_s\":1}")).isPresent());
        assertFalse(RouteAssignment.fromJson(new JSONObject("{\"exit\":2,\"path\":[0,1],\"eta_s\":1}")).isPresent()); // ends elsewhere
        assertFalse(RouteAssignment.fromJson(new JSONObject("{\"exit\":2,\"path\":[0,1,2],\"eta_s\":-1}")).isPresent());
        assertFalse(RouteAssignment.fromJson(new JSONObject("{\"path\":null}")).isPresent());
    }

    @Test public void usableRouteIsAcceptedFromItsStart() throws Exception {
        RouteAssignment r = route("{\"exit\":2,\"path\":[0,1,2],\"eta_s\":11}");
        assertTrue(r.isUsable(building, hazards, 0));
        assertFalse(r.isUsable(building, hazards, 1));                 // phone moved on: stale route
    }

    @Test public void routeThroughWallsLockedDoorsOrFireIsRejected() throws Exception {
        assertFalse(route("{\"exit\":2,\"path\":[0,2],\"eta_s\":5}").isUsable(building, hazards, 0));   // no corridor 0-2
        RouteAssignment r = route("{\"exit\":2,\"path\":[0,1,2],\"eta_s\":11}");
        hazards.closeEdge(1, 2);
        assertFalse(r.isUsable(building, hazards, 0));                 // door locked since the server sent it
        hazards.openEdge(1, 2);
        hazards.setRisk(1, 1.0);
        assertFalse(r.isUsable(building, hazards, 0));                 // fire in the hall
        hazards.setRisk(1, 0);
        hazards.blockExit(2);
        assertFalse(r.isUsable(building, hazards, 0));                 // exit blocked
    }

    @Test public void startingInsideAFireZoneIsAllowed() throws Exception {
        hazards.setRisk(0, 1.0);                                        // you may leave a burning room
        assertTrue(route("{\"exit\":2,\"path\":[0,1,2],\"eta_s\":11}").isUsable(building, hazards, 0));
    }
}