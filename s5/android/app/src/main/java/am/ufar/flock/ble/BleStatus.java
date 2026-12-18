package am.ufar.flock.ble;

import android.content.Context;
import android.location.LocationManager;
import android.os.Build;

import org.altbeacon.beacon.BeaconManager;

/**
 * Why scanning may not work right now, so the UI can tell the user exactly what to fix
 * instead of silently showing "no beacons".
 */
public enum BleStatus {
    READY("Scanning"),
    PERMISSION_MISSING("Allow Bluetooth and location permissions"),
    BLUETOOTH_OFF("Turn on Bluetooth"),
    LOCATION_OFF("Turn on Location (Android needs it for Bluetooth scanning)"),
    NOT_SUPPORTED("This phone does not support Bluetooth Low Energy");

    private final String userMessage;

    BleStatus(String userMessage) { this.userMessage = userMessage; }

    public String userMessage() { return userMessage; }

    public static BleStatus check(Context context) {
        if (!BlePermissions.missing(context).isEmpty()) return PERMISSION_MISSING;
        try {
            if (!BeaconManager.getInstanceForApplication(context).checkAvailability()) return BLUETOOTH_OFF;
        } catch (RuntimeException e) {          // BleNotAvailableException is a RuntimeException
            return NOT_SUPPORTED;
        }
        return isLocationEnabled(context) ? READY : LOCATION_OFF;
    }

    private static boolean isLocationEnabled(Context context) {
        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) return lm.isLocationEnabled();
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
    }
}