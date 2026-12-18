package am.ufar.flock.positioning;

/**
 * Exponential moving average: smoothed = alpha * sample + (1 - alpha) * previous.
 * O(1) time and memory per beacon. Higher alpha reacts faster but is noisier.
 */
public final class ExponentialMovingAverage implements SignalFilter {
    private final double alpha;

    /** @param alpha weight of the newest sample, in (0, 1] */
    public ExponentialMovingAverage(double alpha) {
        if (!(alpha > 0 && alpha <= 1)) throw new IllegalArgumentException("alpha must be in (0, 1]");
        this.alpha = alpha;
    }

    @Override public double apply(double previous, double sample) {
        return Double.isNaN(previous) ? sample : alpha * sample + (1 - alpha) * previous;
    }
}