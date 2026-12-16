package am.ufar.flock.positioning;

import java.util.Locale;
import java.util.regex.Pattern;

/** One beacon heard in a scan: which building (UUID) + which beacon and how strong (immutable). */
public final class ScannedBeacon {
    private static final Pattern UUID = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private final String uuid;
    private final BeaconReading reading;

    private ScannedBeacon(String uuid, BeaconReading reading) {
        this.uuid = uuid;
        this.reading = reading;
    }

    /** @throws IllegalArgumentException for a malformed UUID or a null reading */
    public static ScannedBeacon of(String uuid, BeaconReading reading) {
        if (uuid == null || reading == null) throw new IllegalArgumentException("null argument");
        String normalised = uuid.toLowerCase(Locale.ROOT);
        if (!UUID.matcher(normalised).matches()) throw new IllegalArgumentException("invalid UUID: " + uuid);
        return new ScannedBeacon(normalised, reading);
    }

    /** Lower-case UUID, identical format to {@code Building.beaconUuid()}. */
    public String uuid() { return uuid; }

    public BeaconReading reading() { return reading; }

    @Override public String toString() { return uuid + "/" + reading; }
}