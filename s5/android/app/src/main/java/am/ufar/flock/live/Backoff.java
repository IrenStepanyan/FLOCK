package am.ufar.flock.live;

import java.util.function.DoubleSupplier;

/**
 * Exponential backoff with jitter for reconnecting: 1 s, 2 s, 4 s ... up to 30 s, each randomised
 * by +-20 %. Prevents hundreds of phones from hammering a recovering server at the same moment.
 */
public final class Backoff {
    private final long baseMs;
    private final long maxMs;
    private final DoubleSupplier random;     // injected -> deterministic tests
    private int attempt;

    public Backoff(long baseMs, long maxMs, DoubleSupplier random) {
        if (baseMs <= 0 || maxMs < baseMs || random == null) throw new IllegalArgumentException("invalid backoff");
        this.baseMs = baseMs;
        this.maxMs = maxMs;
        this.random = random;
    }

    public static Backoff standard() { return new Backoff(1_000, 30_000, Math::random); }

    /** Delay before the next reconnect attempt. */
    public long nextDelayMs() {
        long exp = baseMs << Math.min(attempt, 20);                    // shift capped: no overflow
        long capped = Math.min(exp, maxMs);
        attempt++;
        double jitter = 0.8 + 0.4 * random.getAsDouble();               // 0.8 .. 1.2 (+-20 %)
        return Math.max(baseMs / 2, Math.round(capped * jitter));
    }

    /** Call after a successful connection. */
    public void reset() { attempt = 0; }
}