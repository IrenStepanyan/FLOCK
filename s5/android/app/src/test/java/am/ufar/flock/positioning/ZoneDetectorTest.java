package am.ufar.flock.positioning;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.Before;
import org.junit.Test;

public class ZoneDetectorTest {

    /** Test double for time: we move the clock by hand instead of sleeping. */
    private static final class FakeClock {
        long now = 0;
        void advance(long ms) { now += ms; }
    }

    private FakeClock clock;
    private ZoneDetector detector;

    @Before public void setUp() {
        clock = new FakeClock();
        detector = new ZoneDetector(ZoneDetector.Config.defaults(), new ExponentialMovingAverage(0.3), () -> clock.now);
    }

    // helpers: one "scan" = readings given as {major, minor, rssi} triples, 1 s apart
    private Optional<BeaconId> scan(int[]... beacons) {
        List<BeaconReading> readings = new ArrayList<>();
        for (int[] b : beacons) readings.add(BeaconReading.of(BeaconId.of(b[0], b[1]), b[2]));
        clock.advance(1_000);
        return detector.update(readings);
    }

    private Optional<BeaconId> scanTimes(int times, int[]... beacons) {
        Optional<BeaconId> last = Optional.empty();
        for (int i = 0; i < times; i++) last = scan(beacons);
        return last;
    }

    private static int[] b(int major, int minor, int rssi) { return new int[]{major, minor, rssi}; }

    // behaviour

    @Test public void picksStrongestBeacon() {
        Optional<BeaconId> zone = scanTimes(5, b(3, 8, -60), b(3, 10, -75));
        assertEquals(BeaconId.of(3, 8), zone.get());
        assertEquals(3, zone.get().floor());
    }

    @Test public void doesNotJumpOnOneStrongReading() {
        scanTimes(5, b(3, 8, -60), b(3, 10, -75));
        assertEquals(BeaconId.of(3, 8), scan(b(3, 8, -70), b(3, 10, -55)).get());       // one spike: stay
        assertEquals(BeaconId.of(3, 10), scanTimes(4, b(3, 8, -75), b(3, 10, -50)).get()); // sustained: switch
    }

    @Test public void oneLoudBeaconFromAnotherFloorCannotWin() {
        Optional<BeaconId> zone = scanTimes(3, b(2, 1, -58), b(3, 8, -60), b(3, 10, -62), b(3, 11, -63));
        assertEquals(3, zone.get().floor());
        assertEquals(BeaconId.of(3, 8), zone.get());
    }

    @Test public void onlyOneFloorHeardStillGivesPosition() {
        assertEquals(BeaconId.of(2, 1), scan(b(2, 1, -80)).get());
    }

    @Test public void silentBeaconsExpireAndPositionBecomesUnknown() {
        scanTimes(3, b(3, 8, -60));
        clock.advance(6_000);                                     // > 5 s without readings
        assertFalse(detector.update(new ArrayList<>()).isPresent());
    }

    @Test public void expiredCurrentZoneIsReplacedImmediately() {
        scanTimes(3, b(3, 8, -60), b(3, 10, -80));
        clock.advance(6_000);
        // beacon 8 went silent; 10 is the only one left -> switch without waiting for hysteresis
        assertEquals(BeaconId.of(3, 10), scan(b(3, 10, -80)).get());
    }

    @Test public void noReadingsMeansNoPosition() {
        assertFalse(detector.update(new ArrayList<>()).isPresent());
        assertFalse(detector.update(null).isPresent());
    }

    @Test public void memoryIsBoundedAgainstBeaconFloods() {
        ZoneDetector small = new ZoneDetector(
                ZoneDetector.Config.builder().maxTrackedBeacons(2).build(),
                new ExponentialMovingAverage(0.3), () -> clock.now);
        List<BeaconReading> flood = Arrays.asList(
                BeaconReading.of(BeaconId.of(3, 1), -70),
                BeaconReading.of(BeaconId.of(3, 2), -71),
                BeaconReading.of(BeaconId.of(3, 3), -40));               // third one is ignored
        assertEquals(BeaconId.of(3, 1), small.update(flood).get());
    }

    //input validation

    @Test public void rejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> BeaconReading.of(BeaconId.of(3, 8), 0));
        assertThrows(IllegalArgumentException.class, () -> BeaconReading.of(BeaconId.of(3, 8), -200));
        assertThrows(IllegalArgumentException.class, () -> BeaconId.of(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> BeaconId.of(0, 70_000));
        assertThrows(IllegalArgumentException.class, () -> new ExponentialMovingAverage(0));
        assertThrows(IllegalArgumentException.class, () -> ZoneDetector.Config.builder().confirmations(0).build());
    }

    @Test public void filterSmoothsTowardsNewValues() {
        SignalFilter ema = new ExponentialMovingAverage(0.3);
        assertEquals(-60.0, ema.apply(Double.NaN, -60), 1e-9);           // first sample taken as is
        assertEquals(-63.0, ema.apply(-60, -70), 1e-9);                  // 0.3*-70 + 0.7*-60
    }
}