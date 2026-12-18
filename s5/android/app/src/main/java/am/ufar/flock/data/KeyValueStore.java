package am.ufar.flock.data;

/**
 * Minimal persistent key-value storage. Lets the repository be unit-tested with an in-memory
 * implementation instead of Android's SharedPreferences (Dependency Inversion principle).
 */
public interface KeyValueStore {
    String getString(String key);           // null if absent

    void putString(String key, String value);

    long getLong(String key, long fallback);

    void putLong(String key, long value);

    void remove(String key);
}