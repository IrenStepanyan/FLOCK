package am.ufar.flock.building;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

public class HazardStateTest {
    private HazardState hazards;

    @Before public void setUp() throws Exception {
        hazards = new HazardState(BuildingParser.parse(TestBuildings.json()).building());
    }

    @Test public void riskCanBeSetAndCleared() {
        hazards.setRisk(1, 0.7);
        assertEquals(0.7, hazards.risk(1), 1e-9);
        hazards.setRisk(1, 0);
        assertEquals(0.0, hazards.risk(1), 1e-9);
        assertTrue(hazards.risks().isEmpty());              // zero risk is not stored
    }

    @Test public void doorsCloseAndOpenInBothDirections() {
        hazards.closeEdge(3, 1);
        assertFalse(hazards.isEdgeOpen(1, 3));
        hazards.openEdge(1, 3);
        assertTrue(hazards.isEdgeOpen(3, 1));
    }

    @Test public void exitsCanBeBlocked() {
        hazards.blockExit(2);
        assertTrue(hazards.isExitBlocked(2));
        hazards.openExit(2);
        assertFalse(hazards.isExitBlocked(2));
    }

    @Test public void invalidChangesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> hazards.setRisk(99, 0.5));    // unknown node
        assertThrows(IllegalArgumentException.class, () -> hazards.setRisk(1, -0.1));
        assertThrows(IllegalArgumentException.class, () -> hazards.setRisk(1, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> hazards.closeEdge(0, 2));     // no such edge
        assertThrows(IllegalArgumentException.class, () -> hazards.blockExit(1));        // not an exit
    }

    @Test public void edgeKeysAreUniqueAndSymmetric() {
        assertEquals(HazardState.edgeKey(1, 3), HazardState.edgeKey(3, 1));
        assertNotEquals(HazardState.edgeKey(1, 3), HazardState.edgeKey(1, 4));
        assertNotEquals(HazardState.edgeKey(0, 65_535), HazardState.edgeKey(1, 0));
    }
}