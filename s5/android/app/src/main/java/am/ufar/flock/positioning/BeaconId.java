package am.ufar.flock.positioning;

/**
 * Identity of one FLOCK beacon inside a building (immutable value object).
 * major = floor number, minor = zone (graph node) id — both 16-bit values per the iBeacon format.
 */
public final class BeaconId {
    private static final int MAX_16_BIT = 0xFFFF;

    private final int major;
    private final int minor;

    private BeaconId(int major, int minor) {
        this.major = major;
        this.minor = minor;
    }

    /** @throws IllegalArgumentException if major/minor are outside the iBeacon range 0..65535 */
    public static BeaconId of(int major, int minor) {
        if (major < 0 || major > MAX_16_BIT || minor < 0 || minor > MAX_16_BIT) {
            throw new IllegalArgumentException("major/minor must be in 0.." + MAX_16_BIT);
        }
        return new BeaconId(major, minor);
    }

    public int floor() { return major; }

    public int zone() { return minor; }

    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BeaconId)) return false;
        BeaconId other = (BeaconId) o;
        return major == other.major && minor == other.minor;
    }

    @Override public int hashCode() { return 31 * major + minor; }

    /** Same "major-minor" key the building file uses, e.g. "3-8". */
    @Override public String toString() { return major + "-" + minor; }
}