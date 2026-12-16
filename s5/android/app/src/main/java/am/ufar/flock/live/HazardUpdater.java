package am.ufar.flock.live;

import am.ufar.flock.building.HazardState;
import am.ufar.flock.data.RouteAssignment;

/**
 * Applies live hazard events to the local {@link HazardState}, so offline routing always uses
 * the latest known fire zones and locked doors. Events that do not fit the local map (unknown
 * node, edge that does not exist) are ignored and counted instead of crashing.
 * Routes are not hazards: they are handled by the controller.
 */
public class HazardUpdater implements LiveEventHandler {
    private final HazardState hazards;
    private int rejected;

    public HazardUpdater(HazardState hazards) {
        if (hazards == null) throw new IllegalArgumentException("hazards is required");
        this.hazards = hazards;
    }

    @Override public void onAlarm(boolean raised) { hazards.setAlarm(raised); }

    @Override public void onZoneRisk(int node, double risk) {
        try {
            hazards.setRisk(node, risk);
        } catch (IllegalArgumentException e) {
            rejected++;
        }
    }

    @Override public void onDoorChanged(int u, int v, boolean open) {
        try {
            if (open) hazards.openEdge(u, v); else hazards.closeEdge(u, v);
        } catch (IllegalArgumentException e) {
            rejected++;
        }
    }

    @Override public void onExitChanged(int exit, boolean open) {
        try {
            if (open) hazards.openExit(exit); else hazards.blockExit(exit);
        } catch (IllegalArgumentException e) {
            rejected++;
        }
    }

    @Override public void onRoute(RouteAssignment route) { /* not a hazard */ }

    /** Number of events that did not match the local map (useful for diagnostics). */
    public int rejectedCount() { return rejected; }
}