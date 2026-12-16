package am.ufar.flock.data;

import java.util.Optional;
import java.util.function.LongSupplier;

import am.ufar.flock.building.BuildingFormatException;
import am.ufar.flock.building.BuildingParser;
import am.ufar.flock.building.BuildingSnapshot;

/**
 * Repository for the offline building map: the rest of the app asks for "the building" and does
 * not care whether it came from storage or the network.
 *
 * <p>Rules:
 * <ul>
 *   <li>Only validated data is stored (it is parsed before saving).</li>
 *   <li>Corrupted stored data is wiped instead of crashing the app.</li>
 *   <li>Privacy: the map is deleted after {@code forgetAfterMs} without hearing the building's beacons.</li>
 * </ul>
 */
public final class BuildingRepository {
    static final String KEY_JSON = "building_json";
    static final String KEY_LAST_SEEN = "last_beacon_seen_ms";

    private final KeyValueStore store;
    private final LongSupplier clock;
    private final long forgetAfterMs;

    public BuildingRepository(KeyValueStore store, LongSupplier clock, long forgetAfterMs) {
        if (store == null || clock == null) throw new IllegalArgumentException("null argument");
        if (forgetAfterMs <= 0) throw new IllegalArgumentException("forgetAfterMs must be > 0");
        this.store = store;
        this.clock = clock;
        this.forgetAfterMs = forgetAfterMs;
    }

    /** Validates and stores a building received from the server. Invalid data is rejected, not stored. */
    public BuildingSnapshot save(String json) throws BuildingFormatException {
        BuildingSnapshot snapshot = BuildingParser.parse(json);   // throws before anything is written
        store.putString(KEY_JSON, json);
        markBeaconSeen();
        return snapshot;
    }

    /** The cached building, or empty if none / corrupted (corrupted data is deleted). */
    public Optional<BuildingSnapshot> load() {
        String json = store.getString(KEY_JSON);
        if (json == null) return Optional.empty();
        try {
            return Optional.of(BuildingParser.parse(json));
        } catch (BuildingFormatException e) {
            clear();
            return Optional.empty();
        }
    }

    /** Call whenever a beacon of the cached building is heard. */
    public void markBeaconSeen() { store.putLong(KEY_LAST_SEEN, clock.getAsLong()); }

    /** Deletes the map if the building's beacons have not been heard for too long. @return true if deleted */
    public boolean forgetIfAway() {
        if (store.getString(KEY_JSON) == null) return false;
        long lastSeen = store.getLong(KEY_LAST_SEEN, 0);
        if (clock.getAsLong() - lastSeen > forgetAfterMs) {
            clear();
            return true;
        }
        return false;
    }

    public void clear() {
        store.remove(KEY_JSON);
        store.remove(KEY_LAST_SEEN);
    }
}