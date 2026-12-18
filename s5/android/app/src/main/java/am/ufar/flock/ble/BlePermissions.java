package am.ufar.flock.ble;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Which runtime permissions BLE beacon scanning needs on this Android version (least privilege:
 * scanning only — the app never connects to a beacon, so BLUETOOTH_CONNECT is not requested).
 */
public final class BlePermissions {
    static final int ANDROID_12 = 31;

    private BlePermissions() {}

    /** Pure function of the Android version, so it can be unit-tested. */
    public static List<String> required(int sdkInt) {
        List<String> p = new ArrayList<>();
        // Android 12+ only honours FINE location if COARSE is requested in the same dialog
        p.add(Manifest.permission.ACCESS_FINE_LOCATION);
        p.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (sdkInt >= ANDROID_12) p.add(Manifest.permission.BLUETOOTH_SCAN);
        return Collections.unmodifiableList(p);
    }

    /** Permissions from {@link #required(int)} that the user has not granted yet. */
    public static List<String> missing(Context context) {
        List<String> missing = new ArrayList<>();
        for (String p : required(Build.VERSION.SDK_INT)) {
            if (context.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        }
        return missing;
    }
}