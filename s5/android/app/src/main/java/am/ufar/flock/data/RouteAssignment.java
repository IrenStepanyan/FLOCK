package am.ufar.flock.data;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import am.ufar.flock.building.Building;
import am.ufar.flock.building.HazardState;

/**
 * A route the server assigned to this phone (capacity-aware: it knows where everyone else is).
 * Immutable. Before use it is checked against the local map, so a wrong or stale server route
 * can never send the person through a wall, a locked door or a fire zone.
 */
public final class RouteAssignment {
    static final int MAX_PATH_LENGTH = 1_000;
    static final double FIRE_THRESHOLD = 0.8;

    private final int exit;
    private final List<Integer> path;
    private final double etaSeconds;

    private RouteAssignment(int exit, List<Integer> path, double etaSeconds) {
        this.exit = exit;
        this.path = Collections.unmodifiableList(path);
        this.etaSeconds = etaSeconds;
    }

    /** Parses {"exit":13,"path":[8,9,13],"eta_s":21.5}. Empty for null/absent/malformed routes. */
    public static Optional<RouteAssignment> fromJson(JSONObject o) {
        if (o == null) return Optional.empty();
        try {
            JSONArray p = o.optJSONArray("path");
            if (p == null || p.length() == 0 || p.length() > MAX_PATH_LENGTH) return Optional.empty();
            List<Integer> path = new ArrayList<>(p.length());
            for (int i = 0; i < p.length(); i++) path.add(p.getInt(i));
            double eta = o.getDouble("eta_s");
            int exit = o.getInt("exit");
            if (!(eta >= 0) || Double.isInfinite(eta) || path.get(path.size() - 1) != exit) return Optional.empty();
            return Optional.of(new RouteAssignment(exit, path, eta));
        } catch (JSONException e) {                  // separate blocks: on Android JSONException is checked,
            return Optional.empty();                    // in desktop org.json it is a RuntimeException
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /**
     * True if this route is safe to follow from {@code start} right now: it starts there, every step
     * is a real open corridor, it passes no fire zone and ends at an open exit.
     */
    public boolean isUsable(Building building, HazardState hazards, int start) {
        if (path.get(0) != start) return false;
        for (int i = 0; i < path.size(); i++) {
            int n = path.get(i);
            if (!building.hasNode(n)) return false;
            if (i > 0) {
                int prev = path.get(i - 1);
                if (!building.length(prev, n).isPresent() || !hazards.isEdgeOpen(prev, n)) return false;
                if (hazards.risk(n) >= FIRE_THRESHOLD) return false;      // never walk INTO fire
            }
        }
        return building.node(exit).isExit() && !hazards.isExitBlocked(exit);
    }

    public int exit() { return exit; }

    public List<Integer> path() { return path; }

    public double etaSeconds() { return etaSeconds; }
}