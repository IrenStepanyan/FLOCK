package am.ufar.flock.live;

import am.ufar.flock.data.RouteAssignment;

/**
 * Receives live events from the server (Visitor pattern: each event calls the matching method,
 * so adding a new event type is a compile error until every handler supports it — no forgotten cases).
 */
public interface LiveEventHandler {
    void onAlarm(boolean raised);

    void onZoneRisk(int node, double risk);

    void onDoorChanged(int u, int v, boolean open);

    void onExitChanged(int exit, boolean open);

    /** A capacity-aware route the server computed for THIS phone. */
    void onRoute(RouteAssignment route);
}