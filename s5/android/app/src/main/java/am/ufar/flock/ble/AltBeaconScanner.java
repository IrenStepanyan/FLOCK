package am.ufar.flock.ble;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import org.altbeacon.beacon.Beacon;
import org.altbeacon.beacon.BeaconManager;
import org.altbeacon.beacon.BeaconParser;
import org.altbeacon.beacon.RangeNotifier;
import org.altbeacon.beacon.Region;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import am.ufar.flock.positioning.BeaconId;
import am.ufar.flock.positioning.BeaconReading;
import am.ufar.flock.positioning.BeaconScanner;
import am.ufar.flock.positioning.ScannedBeacon;

/**
 * Adapter: the Android Beacon Library (AltBeacon) behind our {@link BeaconScanner} interface.
 * This is the ONLY class that knows the library; it converts library objects into validated
 * {@link ScannedBeacon} values and drops anything malformed instead of crashing.
 * The library itself handles Android's scan-rate limits (max 5 scan starts per 30 s).
 */
public final class AltBeaconScanner implements BeaconScanner {
    private static final String TAG = "FLOCK/ble";
    private static final String IBEACON_LAYOUT = "m:2-3=0215,i:4-19,i:20-21,i:22-23,p:24-24";
    private static final long IBEACON_TYPE_CODE = 0x0215L;
    private static final long SCAN_PERIOD_MS = 1_100;          // one result batch per ~1.1 s

    private final BeaconManager manager;
    private final Region region = new Region("flock-all", null, null, null);   // filtered by UUID later
    private final Handler mainThread = new Handler(Looper.getMainLooper());
    private RangeNotifier notifier;

    public AltBeaconScanner(Context context) {
        manager = BeaconManager.getInstanceForApplication(context.getApplicationContext());
        if (!hasIBeaconParser()) {
            manager.getBeaconParsers().add(new BeaconParser().setBeaconLayout(IBEACON_LAYOUT));
        }
        manager.setForegroundScanPeriod(SCAN_PERIOD_MS);
        manager.setForegroundBetweenScanPeriod(0);
    }

    @Override public void start(Listener listener) {
        if (listener == null) throw new IllegalArgumentException("listener is required");
        stop();
        notifier = (beacons, r) -> {
            List<ScannedBeacon> converted = convert(beacons);
            mainThread.post(() -> listener.onScan(converted));     // contract: main thread
        };
        manager.addRangeNotifier(notifier);
        manager.startRangingBeacons(region);
    }

    @Override public void stop() {
        if (notifier == null) return;
        manager.stopRangingBeacons(region);
        manager.removeRangeNotifier(notifier);
        notifier = null;
    }

    /** Library objects -> our validated value objects; malformed packets are skipped. */
    private static List<ScannedBeacon> convert(Collection<Beacon> beacons) {
        if (beacons == null || beacons.isEmpty()) return Collections.emptyList();
        List<ScannedBeacon> out = new ArrayList<>(beacons.size());
        for (Beacon b : beacons) {
            try {
                if (b.getIdentifiers().size() < 3 || !BeaconReading.isValidRssi(b.getRssi())) continue;
                BeaconId id = BeaconId.of(b.getId2().toInt(), b.getId3().toInt());
                out.add(ScannedBeacon.of(b.getId1().toString(), BeaconReading.of(id, b.getRssi())));
            } catch (RuntimeException e) {
                Log.w(TAG, "skipping malformed beacon packet");     // never log identifiers/locations
            }
        }
        return out;
    }

    private boolean hasIBeaconParser() {
        for (BeaconParser p : manager.getBeaconParsers()) {
            Long code = p.getMatchingBeaconTypeCode();
            if (code != null && code == IBEACON_TYPE_CODE) return true;
        }
        return false;
    }
}