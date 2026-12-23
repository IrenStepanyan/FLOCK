package am.ufar.flock.routing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A route to an exit computed on the phone. Immutable value object. */
public final class EvacRoute {
    private final int exit;
    private final List<Integer> path;
    private final double etaSeconds;

    EvacRoute(int exit, List<Integer> path, double etaSeconds) {
        if (path == null || path.isEmpty() || path.get(path.size() - 1) != exit || !(etaSeconds >= 0)) {
            throw new IllegalArgumentException("invalid route");
        }
        this.exit = exit;
        this.path = Collections.unmodifiableList(new ArrayList<>(path));
        this.etaSeconds = etaSeconds;
    }

    public int exit() { return exit; }

    /** Node ids from the start zone to the exit (inclusive). */
    public List<Integer> path() { return path; }

    public double etaSeconds() { return etaSeconds; }

    @Override public String toString() { return path + " -> exit " + exit + " (" + Math.round(etaSeconds) + " s)"; }
}