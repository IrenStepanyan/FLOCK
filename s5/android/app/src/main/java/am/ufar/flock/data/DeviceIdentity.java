package am.ufar.flock.data;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * A random, anonymous id for this app installation (privacy: no name, phone number, IMEI or
 * account — only a random UUID the server uses to tell phones apart during an emergency).
 */
public final class DeviceIdentity {
    static final String KEY = "device_id";
    private static final Pattern VALID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private DeviceIdentity() {}

    /** Returns the stored id, or creates and stores a new random one. */
    public static String getOrCreate(KeyValueStore store) {
        String id = store.getString(KEY);
        if (id == null || !VALID.matcher(id).matches()) {
            id = UUID.randomUUID().toString();       // cryptographically strong random (type 4 UUID)
            store.putString(KEY, id);
        }
        return id;
    }
}