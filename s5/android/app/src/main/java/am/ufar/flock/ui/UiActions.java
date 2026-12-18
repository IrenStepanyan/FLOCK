package am.ufar.flock.ui;

/** What the user can do on the screen. The page calls these through {@link FlockBridge}. */
public interface UiActions {
    void onPageReady();

    void onTrappedPressed();

    void onWheelchairChanged(boolean wheelchair);

    /** Demo fallback only: choose the zone by hand when Bluetooth is unavailable. */
    void onZonePicked(int zoneId);
}