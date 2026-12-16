package am.ufar.flock.data;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Adapter: Android SharedPreferences behind the {@link KeyValueStore} interface.
 * MODE_PRIVATE = stored in the app's sandbox; other apps cannot read it.
 */
public final class SharedPreferencesStore implements KeyValueStore {
    private final SharedPreferences prefs;

    public SharedPreferencesStore(Context context, String name) {
        this.prefs = context.getApplicationContext().getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    @Override public String getString(String key) { return prefs.getString(key, null); }

    @Override public void putString(String key, String value) { prefs.edit().putString(key, value).apply(); }

    @Override public long getLong(String key, long fallback) { return prefs.getLong(key, fallback); }

    @Override public void putLong(String key, long value) { prefs.edit().putLong(key, value).apply(); }

    @Override public void remove(String key) { prefs.edit().remove(key).apply(); }
}