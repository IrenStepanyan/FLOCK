package am.ufar.flock.positioning;

/**
 * One received signal from one beacon (immutable value object).
 * RSSI is in dBm: closer to 0 = stronger = nearer. Valid BLE values are -127..-1;
 * Android reports 0 when a reading is broken, so 0 is rejected.
 */
public final class BeaconReading {
    public static final int MIN_RSSI = -127;
    public static final int MAX_RSSI = -1;

    private final BeaconId id;
    private final int rssi;

    private BeaconReading(BeaconId id, int rssi) {
        this.id = id;
        this.rssi = rssi;
    }

    public static boolean isValidRssi(int rssi) {
        return rssi >= MIN_RSSI && rssi <= MAX_RSSI;
    }

    /** @throws IllegalArgumentException for a null id or an invalid RSSI */
    public static BeaconReading of(BeaconId id, int rssi) {
        if (id == null) throw new IllegalArgumentException("id is required");
        if (!isValidRssi(rssi)) throw new IllegalArgumentException("invalid RSSI: " + rssi);
        return new BeaconReading(id, rssi);
    }

    public BeaconId id() { return id; }

    public int rssi() { return rssi; }

    @Override public String toString() { return id + "@" + rssi + "dBm"; }
}