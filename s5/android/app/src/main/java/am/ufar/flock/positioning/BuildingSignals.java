package am.ufar.flock.positioning;

import java.util.Collections;
import java.util.List;

/** The readings that belong to one building (one beacon UUID), taken from a scan (immutable). */
public final class BuildingSignals {
    private final String uuid;
    private final List<BeaconReading> readings;

    BuildingSignals(String uuid, List<BeaconReading> readings) {
        this.uuid = uuid;
        this.readings = Collections.unmodifiableList(readings);
    }

    public String uuid() { return uuid; }

    public List<BeaconReading> readings() { return readings; }
}