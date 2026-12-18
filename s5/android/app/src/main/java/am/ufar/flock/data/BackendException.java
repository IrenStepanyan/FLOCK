package am.ufar.flock.data;

/** The backend could not be reached or answered with an error. Callers fall back to offline mode. */
public final class BackendException extends Exception {
    private static final long serialVersionUID = 1L;

    public BackendException(String message) { super(message); }

    public BackendException(String message, Throwable cause) { super(message, cause); }
}