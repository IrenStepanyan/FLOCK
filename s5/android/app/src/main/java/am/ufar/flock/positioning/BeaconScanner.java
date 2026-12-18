package am.ufar.flock.positioning;

import java.util.List;

/**
 * Source of BLE scan results (Observer pattern: results are pushed to a listener).
 * The app depends on this interface, not on a Bluetooth library, so the library can be replaced
 * and the logic tested with a fake scanner.
 */
public interface BeaconScanner {

    interface Listener {
        /** Called about once per second, always on the main thread. May be empty. */
        void onScan(List<ScannedBeacon> beacons);
    }

    /** Starts scanning; calling it twice replaces the listener. */
    void start(Listener listener);

    /** Stops scanning; safe to call when not started. */
    void stop();
}