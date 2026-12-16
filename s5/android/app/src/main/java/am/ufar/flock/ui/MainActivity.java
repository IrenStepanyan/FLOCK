package am.ufar.flock.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import am.ufar.flock.ble.AltBeaconScanner;
import am.ufar.flock.ble.BlePermissions;
import am.ufar.flock.ble.BleStatus;
import am.ufar.flock.positioning.BeaconId;
import am.ufar.flock.positioning.BeaconReading;
import am.ufar.flock.positioning.BeaconScanner;
import am.ufar.flock.positioning.BuildingSignalSelector;
import am.ufar.flock.positioning.BuildingSignals;
import am.ufar.flock.positioning.ScannedBeacon;
import am.ufar.flock.positioning.ZoneDetector;

/**
 * TEMPORARY Step-4 screen: verifies BLE positioning on a real phone.
 * Shows scanner status, the stable zone/floor, and the raw signals. Replaced in Step 7.
 * Scanning runs only while the screen is visible (onStart/onStop) to save battery.
 */
public class MainActivity extends Activity {
    private static final String FLOCK_UUID_PREFIX = "f10c0000";
    private static final int PERMISSION_REQUEST = 1;

    private TextView output;
    private BeaconScanner scanner;
    private final BuildingSignalSelector selector = new BuildingSignalSelector(FLOCK_UUID_PREFIX);
    private final ZoneDetector detector = ZoneDetector.withDefaults();
    private int scansReceived;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        output = new TextView(this);
        output.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        output.setTypeface(Typeface.MONOSPACE);
        int pad = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 20, getResources().getDisplayMetrics());
        output.setPadding(pad, pad * 2, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(output);
        setContentView(scroll);
        scanner = new AltBeaconScanner(this);
    }

    @Override
    protected void onStart() {
        super.onStart();
        List<String> missing = BlePermissions.missing(this);
        if (!missing.isEmpty()) {
            show(BleStatus.PERMISSION_MISSING.userMessage());
            requestPermissions(missing.toArray(new String[0]), PERMISSION_REQUEST);
            return;
        }
        startIfReady();
    }

    @Override
    protected void onStop() {
        scanner.stop();
        super.onStop();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST) startIfReady();
    }

    private void startIfReady() {
        BleStatus status = BleStatus.check(this);
        if (status != BleStatus.READY) {
            show("⚠ " + status.userMessage() + "\n\nFix it, then reopen the app.");
            return;
        }
        show("Scanning for FLOCK beacons…");
        scanner.start(this::onScan);
    }

    private void onScan(List<ScannedBeacon> scan) {
        scansReceived++;
        Optional<BuildingSignals> building = selector.select(scan);
        Optional<BeaconId> zone = detector.update(
                building.isPresent() ? building.get().readings() : Collections.<BeaconReading>emptyList());

        StringBuilder sb = new StringBuilder();
        sb.append("Scans: ").append(scansReceived).append('\n');
        sb.append("Building UUID: ").append(building.isPresent() ? building.get().uuid() : "—").append("\n\n");
        sb.append("ZONE : ").append(zone.isPresent() ? zone.get().zone() : "unknown").append('\n');
        sb.append("FLOOR: ").append(zone.isPresent() ? zone.get().floor() : "unknown").append("\n\n");
        sb.append("Raw signals:\n");
        if (building.isPresent()) {
            for (BeaconReading r : building.get().readings()) {
                sb.append("  ").append(r.id()).append("   ").append(r.rssi()).append(" dBm\n");
            }
        } else {
            sb.append("  (no FLOCK beacons heard)\n");
        }
        show(sb.toString());
    }

    private void show(String text) { output.setText(text); }
}