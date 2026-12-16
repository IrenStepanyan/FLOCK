package am.ufar.flock.data;

import java.util.Optional;

/**
 * What the app needs from the FLOCK server. An interface, so the controller (Step 7) can be
 * tested with a fake server and the HTTP library stays replaceable.
 * All methods are blocking: call them from a background thread, never the main thread.
 */
public interface BackendApi {

    /** Building plan + current hazards for the building whose beacons use this UUID (raw JSON). */
    String downloadBuilding(String beaconUuid) throws BackendException;

    /** Reports where this phone is; returns the server's capacity-aware route if an alarm is active. */
    Optional<RouteAssignment> sendLocation(String buildingId, String userId, int node, int floor, boolean wheelchair)
            throws BackendException;

    /** "I'm trapped" button. */
    void sendTrapped(String buildingId, String userId) throws BackendException;
}