package am.ufar.flock.positioning;

/**
 * Strategy for smoothing noisy RSSI readings.
 * The detector does not care HOW smoothing is done, so a better filter (e.g. Kalman) can be
 * plugged in later without touching ZoneDetector (Open/Closed principle).
 */
public interface SignalFilter {

    /**
     * @param previous the current smoothed value, or {@code Double.NaN} for the first sample
     * @param sample   the new raw reading
     * @return the new smoothed value
     */
    double apply(double previous, double sample);
}