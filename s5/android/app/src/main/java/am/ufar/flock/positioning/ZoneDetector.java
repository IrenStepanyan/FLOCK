package am.ufar.flock.positioning;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * Turns noisy BLE readings into a stable position: which floor and which zone the phone is in.
 *
 * <p>Algorithm, per update (n = beacons currently heard, O(n) time):
 * <ol>
 *   <li>Smooth each beacon's RSSI with a {@link SignalFilter} (Strategy pattern).</li>
 *   <li>Forget beacons not heard for {@code expireMs}.</li>
 *   <li>Floor = floor whose {@code floorSampleSize} strongest beacons have the best mean;
 *       missing beacons count as {@code missingDbm}, so one loud beacon from another floor
 *       (e.g. through a stairwell) cannot win.</li>
 *   <li>Zone = strongest beacon on that floor, with hysteresis: switch only if the new beacon is
 *       {@code switchMarginDb} stronger for {@code confirmations} updates in a row.</li>
 * </ol>
 *
 * <p>Not thread-safe: call it from one thread (the main thread in the app).
 */
public final class ZoneDetector {

    /** Tuning parameters (immutable). Build with {@link Config#builder()}. */
    public static final class Config {
        final long expireMs;
        final double switchMarginDb;
        final int confirmations;
        final double missingDbm;
        final int floorSampleSize;
        final int maxTrackedBeacons;

        private Config(Builder b) {
            expireMs = b.expireMs;
            switchMarginDb = b.switchMarginDb;
            confirmations = b.confirmations;
            missingDbm = b.missingDbm;
            floorSampleSize = b.floorSampleSize;
            maxTrackedBeacons = b.maxTrackedBeacons;
        }

        public static Builder builder() { return new Builder(); }

        public static Config defaults() { return builder().build(); }

        /** Builder pattern: readable construction + validation in one place. */
        public static final class Builder {
            private long expireMs = 5_000;
            private double switchMarginDb = 4;
            private int confirmations = 2;
            private double missingDbm = -100;
            private int floorSampleSize = 3;
            private int maxTrackedBeacons = 256;   // memory bound against spoofed-beacon floods

            public Builder expireMs(long v) { expireMs = v; return this; }
            public Builder switchMarginDb(double v) { switchMarginDb = v; return this; }
            public Builder confirmations(int v) { confirmations = v; return this; }
            public Builder missingDbm(double v) { missingDbm = v; return this; }
            public Builder floorSampleSize(int v) { floorSampleSize = v; return this; }
            public Builder maxTrackedBeacons(int v) { maxTrackedBeacons = v; return this; }

            public Config build() {
                require(expireMs > 0, "expireMs must be > 0");
                require(switchMarginDb >= 0, "switchMarginDb must be >= 0");
                require(confirmations >= 1, "confirmations must be >= 1");
                require(missingDbm <= -90, "missingDbm must be a weak signal (<= -90 dBm)");
                require(floorSampleSize >= 1, "floorSampleSize must be >= 1");
                require(maxTrackedBeacons >= 1, "maxTrackedBeacons must be >= 1");
                return new Config(this);
            }

            private static void require(boolean ok, String message) {
                if (!ok) throw new IllegalArgumentException(message);
            }
        }
    }

    /** Smoothed state of one beacon. */
    private static final class Track {
        double rssi = Double.NaN;
        long lastSeenMs;
    }

    private final Config config;
    private final SignalFilter filter;
    private final LongSupplier clock;                       // injected -> deterministic tests
    private final Map<BeaconId, Track> tracks = new HashMap<>();

    private BeaconId current;
    private BeaconId candidate;
    private int candidateCount;

    public ZoneDetector(Config config, SignalFilter filter, LongSupplier clock) {
        if (config == null || filter == null || clock == null) throw new IllegalArgumentException("null argument");
        this.config = config;
        this.filter = filter;
        this.clock = clock;
    }

    /** Production defaults: EMA(0.3) smoothing, wall clock. */
    public static ZoneDetector withDefaults() {
        return new ZoneDetector(Config.defaults(), new ExponentialMovingAverage(0.3), System::currentTimeMillis);
    }

    /**
     * Feed one batch of readings (about once per second).
     * @return the stable current zone, or empty if no beacon has been heard recently
     */
    public Optional<BeaconId> update(Collection<BeaconReading> readings) {
        long now = clock.getAsLong();
        ingest(readings, now);
        expire(now);
        if (tracks.isEmpty()) {
            current = null;
            resetCandidate();
            return Optional.empty();
        }
        int floor = bestFloor();
        BeaconId strongest = strongestOnFloor(floor);
        applyHysteresis(strongest);
        return Optional.of(current);
    }

    /** Current zone without feeding new data. */
    public Optional<BeaconId> current() { return Optional.ofNullable(current); }

    // steps

    private void ingest(Collection<BeaconReading> readings, long now) {
        if (readings == null) return;
        for (BeaconReading r : readings) {
            if (r == null) continue;
            Track t = tracks.get(r.id());
            if (t == null) {
                if (tracks.size() >= config.maxTrackedBeacons) continue;   // bounded memory
                t = new Track();
                tracks.put(r.id(), t);
            }
            t.rssi = filter.apply(t.rssi, r.rssi());
            t.lastSeenMs = now;
        }
    }

    private void expire(long now) {
        for (Iterator<Track> it = tracks.values().iterator(); it.hasNext(); ) {
            if (now - it.next().lastSeenMs > config.expireMs) it.remove();
        }
    }

    /** O(n): keep only the top-k RSSI values per floor instead of sorting all of them. */
    private int bestFloor() {
        int k = config.floorSampleSize;
        Map<Integer, double[]> topPerFloor = new HashMap<>();
        for (Map.Entry<BeaconId, Track> e : tracks.entrySet()) {
            double[] top = topPerFloor.get(e.getKey().floor());
            if (top == null) {
                top = new double[k];
                Arrays.fill(top, config.missingDbm);
                topPerFloor.put(e.getKey().floor(), top);
            }
            insertIntoTopK(top, e.getValue().rssi);
        }
        int bestFloor = Integer.MIN_VALUE;
        double bestMean = Double.NEGATIVE_INFINITY;
        for (Map.Entry<Integer, double[]> e : topPerFloor.entrySet()) {
            double mean = mean(e.getValue());
            // tie-break on the lower floor number so the result is deterministic
            if (mean > bestMean || (mean == bestMean && e.getKey() < bestFloor)) {
                bestMean = mean;
                bestFloor = e.getKey();
            }
        }
        return bestFloor;
    }

    private BeaconId strongestOnFloor(int floor) {
        BeaconId best = null;
        double bestRssi = Double.NEGATIVE_INFINITY;
        for (Map.Entry<BeaconId, Track> e : tracks.entrySet()) {
            if (e.getKey().floor() != floor) continue;
            if (e.getValue().rssi > bestRssi) {
                bestRssi = e.getValue().rssi;
                best = e.getKey();
            }
        }
        return best;   // never null: bestFloor() only returns floors that have beacons
    }

    private void applyHysteresis(BeaconId strongest) {
        Track currentTrack = current == null ? null : tracks.get(current);
        if (currentTrack == null) {                     // first fix, or current beacon expired
            current = strongest;
            resetCandidate();
            return;
        }
        boolean clearlyStronger = !strongest.equals(current)
                && tracks.get(strongest).rssi > currentTrack.rssi + config.switchMarginDb;
        if (!clearlyStronger) {
            resetCandidate();
            return;
        }
        candidateCount = strongest.equals(candidate) ? candidateCount + 1 : 1;
        candidate = strongest;
        if (candidateCount >= config.confirmations) {
            current = strongest;
            resetCandidate();
        }
    }

    //helpers

    /** top[] holds the k largest values seen so far (unsorted); replace the smallest if v is larger. */
    private static void insertIntoTopK(double[] top, double v) {
        int minIdx = 0;
        for (int i = 1; i < top.length; i++) if (top[i] < top[minIdx]) minIdx = i;
        if (v > top[minIdx]) top[minIdx] = v;
    }

    private static double mean(double[] values) {
        double sum = 0;
        for (double v : values) sum += v;
        return sum / values.length;
    }

    private void resetCandidate() {
        candidate = null;
        candidateCount = 0;
    }
}