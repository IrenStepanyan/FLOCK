package am.ufar.flock.live;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import am.ufar.flock.building.BuildingParser;
import am.ufar.flock.building.HazardState;
import am.ufar.flock.building.TestBuildings;

public class HazardUpdaterTest {
    private HazardState hazards;
    private HazardUpdater updater;

    @Before public void setUp() throws Exception {
        hazards = BuildingParser.parse(TestBuildings.json()).hazards();
        updater = new HazardUpdater(hazards);
    }

    @Test public void appliesValidEvents() {
        updater.onAlarm(true);
        updater.onZoneRisk(1, 0.6);
        updater.onDoorChanged(1, 3, false);
        updater.onExitChanged(4, false);
        assertTrue(hazards.isAlarm());
        assertEquals(0.6, hazards.risk(1), 1e-9);
        assertFalse(hazards.isEdgeOpen(3, 1));
        assertTrue(hazards.isExitBlocked(4));
        assertEquals(0, updater.rejectedCount());
    }

    @Test public void eventsThatDoNotMatchTheMapAreCountedNotThrown() {
        updater.onZoneRisk(99, 0.5);          // unknown node
        updater.onDoorChanged(0, 2, false);   // no such corridor
        updater.onExitChanged(1, false);      // not an exit
        assertEquals(3, updater.rejectedCount());
    }
}