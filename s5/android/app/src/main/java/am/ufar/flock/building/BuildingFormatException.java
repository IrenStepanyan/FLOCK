package am.ufar.flock.building;

/** Thrown when building data is malformed or unsafe. Checked on purpose: callers must handle it. */
public final class BuildingFormatException extends Exception {
    private static final long serialVersionUID = 1L;

    public BuildingFormatException(String message) { super(message); }

    public BuildingFormatException(String message, Throwable cause) { super(message, cause); }
}