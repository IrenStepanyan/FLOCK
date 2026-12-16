package am.ufar.flock.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

public class DeviceIdentityTest {

    private static final class InMemoryStore implements KeyValueStore {
        final Map<String, Object> data = new HashMap<>();
        @Override public String getString(String k) { return (String) data.get(k); }
        @Override public void putString(String k, String v) { data.put(k, v); }
        @Override public long getLong(String k, long fallback) { return fallback; }
        @Override public void putLong(String k, long v) { }
        @Override public void remove(String k) { data.remove(k); }
    }

    @Test public void idIsRandomUuidAndStable() {
        InMemoryStore store = new InMemoryStore();
        String id = DeviceIdentity.getOrCreate(store);
        assertTrue(id.matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}"));
        assertEquals(id, DeviceIdentity.getOrCreate(store));            // same install -> same id
    }

    @Test public void differentInstallsGetDifferentIds() {
        assertNotEquals(DeviceIdentity.getOrCreate(new InMemoryStore()), DeviceIdentity.getOrCreate(new InMemoryStore()));
    }

    @Test public void corruptedStoredIdIsReplaced() {
        InMemoryStore store = new InMemoryStore();
        store.putString(DeviceIdentity.KEY, "../../etc/passwd");
        assertNotEquals("../../etc/passwd", DeviceIdentity.getOrCreate(store));
    }
}