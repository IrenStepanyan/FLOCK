package am.ufar.flock.positioning;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class BuildingSignalSelectorTest {
    private static final String TOWER = "f10c0000-0000-4000-8000-000000000003";
    private static final String HOSPITAL = "f10c0000-0000-4000-8000-000000000002";
    private static final String FOREIGN = "aaaa0000-0000-4000-8000-000000000001";   // someone else's beacons

    private final BuildingSignalSelector selector = new BuildingSignalSelector("f10c0000");

    private static ScannedBeacon s(String uuid, int major, int minor, int rssi) {
        return ScannedBeacon.of(uuid, BeaconReading.of(BeaconId.of(major, minor), rssi));
    }

    @Test public void ignoresForeignBeacons() {
        assertFalse(selector.select(Arrays.asList(s(FOREIGN, 1, 1, -40))).isPresent());
    }

    @Test public void keepsOnlyTheChosenBuildingsReadings() {
        BuildingSignals sig = selector.select(Arrays.asList(
                s(TOWER, 3, 8, -60), s(FOREIGN, 1, 1, -40), s(TOWER, 3, 10, -70))).get();
        assertEquals(TOWER, sig.uuid());
        assertEquals(2, sig.readings().size());
    }

    @Test public void buildingWithMoreBeaconsWins() {
        BuildingSignals sig = selector.select(Arrays.asList(
                s(HOSPITAL, 2, 1, -50),                                   // one loud beacon
                s(TOWER, 3, 8, -70), s(TOWER, 3, 10, -72))).get();       // two quieter ones
        assertEquals(TOWER, sig.uuid());
    }

    @Test public void tieIsBrokenByStrongestSignal() {
        BuildingSignals sig = selector.select(Arrays.asList(s(HOSPITAL, 2, 1, -50), s(TOWER, 3, 8, -70))).get();
        assertEquals(HOSPITAL, sig.uuid());
    }

    @Test public void emptyOrNullScanIsSafe() {
        assertFalse(selector.select(new ArrayList<>()).isPresent());
        assertFalse(selector.select(null).isPresent());
        List<ScannedBeacon> withNull = new ArrayList<>();
        withNull.add(null);
        assertFalse(selector.select(withNull).isPresent());
    }

    @Test public void readingsCannotBeModifiedByCaller() {
        BuildingSignals sig = selector.select(Arrays.asList(s(TOWER, 3, 8, -60))).get();
        assertThrows(UnsupportedOperationException.class, () -> sig.readings().clear());
    }

    @Test public void rejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> new BuildingSignalSelector("xyz"));
        assertThrows(IllegalArgumentException.class, () -> new BuildingSignalSelector(""));
        assertThrows(IllegalArgumentException.class,
                () -> ScannedBeacon.of("not-a-uuid", BeaconReading.of(BeaconId.of(3, 8), -60)));
    }

    @Test public void uuidIsNormalisedToLowerCase() {
        assertEquals(TOWER, ScannedBeacon.of(TOWER.toUpperCase(), BeaconReading.of(BeaconId.of(3, 8), -60)).uuid());
    }
}