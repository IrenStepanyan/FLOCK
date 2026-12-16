package am.ufar.flock.ble;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class BlePermissionsTest {

    @Test public void android11AndOlderNeedLocationOnly() {
        List<String> p = BlePermissions.required(30);
        assertEquals(2, p.size());
        assertTrue(p.contains("android.permission.ACCESS_FINE_LOCATION"));
        assertTrue(p.contains("android.permission.ACCESS_COARSE_LOCATION"));
    }

    @Test public void android12AndNewerAlsoNeedBluetoothScan() {
        List<String> p = BlePermissions.required(31);
        assertTrue(p.contains("android.permission.BLUETOOTH_SCAN"));
        assertEquals(3, p.size());
    }

    @Test public void neverAsksForMoreThanNeeded() {
        // least privilege: scanning only, no connecting, no background location
        for (int sdk = 24; sdk <= 36; sdk++) {
            List<String> p = BlePermissions.required(sdk);
            assertFalse(p.contains("android.permission.BLUETOOTH_CONNECT"));
            assertFalse(p.contains("android.permission.ACCESS_BACKGROUND_LOCATION"));
        }
    }
}