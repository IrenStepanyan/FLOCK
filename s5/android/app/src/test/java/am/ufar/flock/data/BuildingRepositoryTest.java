package am.ufar.flock.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;

import am.ufar.flock.building.BuildingFormatException;
import am.ufar.flock.building.TestBuildings;

public class BuildingRepositoryTest {

    /** In-memory fake of the phone's storage. */
    private static final class InMemoryStore implements KeyValueStore {
        final Map<String, Object> data = new HashMap<>();
        @Override public String getString(String k) { return (String) data.get(k); }
        @Override public void putString(String k, String v) { data.put(k, v); }
        @Override public long getLong(String k, long fallback) { Object v = data.get(k); return v == null ? fallback : (Long) v; }
        @Override public void putLong(String k, long v) { data.put(k, v); }
        @Override public void remove(String k) { data.remove(k); }
    }

    private static final long TEN_MINUTES = 10 * 60 * 1000;

    private InMemoryStore store;
    private long now;
    private BuildingRepository repo;

    @Before public void setUp() {
        store = new InMemoryStore();
        now = 1_000_000;
        repo = new BuildingRepository(store, () -> now, TEN_MINUTES);
    }

    @Test public void savedBuildingCanBeLoadedOffline() throws Exception {
        repo.save(TestBuildings.json());
        assertEquals("test_tower", repo.load().get().building().id());
    }

    @Test public void invalidDataIsNeverStored() {
        assertThrows(BuildingFormatException.class, () -> repo.save("{\"evil\":true}"));
        assertNull(store.getString(BuildingRepository.KEY_JSON));
        assertFalse(repo.load().isPresent());
    }

    @Test public void corruptedCacheIsWipedInsteadOfCrashing() {
        store.putString(BuildingRepository.KEY_JSON, "{broken");
        assertFalse(repo.load().isPresent());
        assertNull(store.getString(BuildingRepository.KEY_JSON));
    }

    @Test public void mapIsForgottenAfterLeavingTheBuilding() throws Exception {
        repo.save(TestBuildings.json());
        now += TEN_MINUTES - 1;
        assertFalse(repo.forgetIfAway());                  // still within the window
        now += 2;
        assertTrue(repo.forgetIfAway());                   // gone after 10 min without beacons
        assertFalse(repo.load().isPresent());
    }

    @Test public void hearingBeaconsKeepsTheMap() throws Exception {
        repo.save(TestBuildings.json());
        now += TEN_MINUTES - 1;
        repo.markBeaconSeen();
        now += TEN_MINUTES - 1;
        assertFalse(repo.forgetIfAway());
        assertTrue(repo.load().isPresent());
    }
}