package am.ufar.flock.ui;

/** Which screen the user sees. The HTML page has one section per mode. */
public enum ScreenMode {
    /** No FLOCK building map yet. */
    SEARCHING_BUILDING,
    /** Inside a known building, no alarm. */
    IDLE,
    /** Alarm active, position not known yet. */
    LOCATING,
    /** Alarm active, showing the arrow. */
    GUIDE,
    /** Alarm active, no safe path exists from here. */
    NO_ROUTE,
    /** Alarm active, the person reached an exit. */
    AT_EXIT
}