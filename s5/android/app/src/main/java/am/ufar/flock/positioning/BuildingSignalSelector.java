package am.ufar.flock.positioning;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Picks the FLOCK building the phone is in from a raw scan.
 *
 * <p>Other Bluetooth devices and other organisations' beacons are ignored (UUID prefix filter).
 * If beacons of two FLOCK buildings are heard (e.g. standing between them), the building with the
 * most beacons heard wins; ties go to the strongest single signal, then to the smaller UUID,
 * so the result is deterministic. O(n) per scan.
 */
public final class BuildingSignalSelector {
    private static final Pattern HEX_PREFIX = Pattern.compile("[0-9a-f]{1,8}");

    private final String uuidPrefix;

    /** @param uuidPrefix first hex digits shared by all FLOCK beacon UUIDs, e.g. "f10c0000" */
    public BuildingSignalSelector(String uuidPrefix) {
        if (uuidPrefix == null) throw new IllegalArgumentException("prefix is required");
        String p = uuidPrefix.toLowerCase(Locale.ROOT);
        if (!HEX_PREFIX.matcher(p).matches()) throw new IllegalArgumentException("prefix must be 1-8 hex digits");
        this.uuidPrefix = p;
    }

    public Optional<BuildingSignals> select(List<ScannedBeacon> scan) {
        if (scan == null || scan.isEmpty()) return Optional.empty();
        Map<String, List<BeaconReading>> byBuilding = new HashMap<>();
        Map<String, Integer> strongest = new HashMap<>();
        for (ScannedBeacon b : scan) {
            if (b == null || !b.uuid().startsWith(uuidPrefix)) continue;
            List<BeaconReading> list = byBuilding.get(b.uuid());
            if (list == null) {
                list = new ArrayList<>();
                byBuilding.put(b.uuid(), list);
            }
            list.add(b.reading());
            Integer best = strongest.get(b.uuid());
            if (best == null || b.reading().rssi() > best) strongest.put(b.uuid(), b.reading().rssi());
        }
        String winner = null;
        for (String uuid : byBuilding.keySet()) {
            if (winner == null || isBetter(uuid, winner, byBuilding, strongest)) winner = uuid;
        }
        return winner == null ? Optional.empty() : Optional.of(new BuildingSignals(winner, byBuilding.get(winner)));
    }

    private static boolean isBetter(String a, String b, Map<String, List<BeaconReading>> byBuilding,
                                    Map<String, Integer> strongest) {
        int countA = byBuilding.get(a).size(), countB = byBuilding.get(b).size();
        if (countA != countB) return countA > countB;
        int rssiA = strongest.get(a), rssiB = strongest.get(b);
        if (rssiA != rssiB) return rssiA > rssiB;
        return a.compareTo(b) < 0;
    }
}