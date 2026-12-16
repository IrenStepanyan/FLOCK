package am.ufar.flock.live;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BackoffTest {

    @Test public void doublesUpToTheMaximum() {
        Backoff b = new Backoff(1_000, 30_000, () -> 0.5);     // 0.5 -> jitter factor exactly 1.0
        long[] expected = {1_000, 2_000, 4_000, 8_000, 16_000, 30_000, 30_000};
        for (long e : expected) assertEquals(e, b.nextDelayMs());
    }

    @Test public void resetStartsOver() {
        Backoff b = new Backoff(1_000, 30_000, () -> 0.5);
        b.nextDelayMs();
        b.nextDelayMs();
        b.reset();
        assertEquals(1_000, b.nextDelayMs());
    }

    @Test public void jitterStaysWithinTwentyPercent() {
        Backoff low = new Backoff(1_000, 30_000, () -> 0.0);
        Backoff high = new Backoff(1_000, 30_000, () -> 0.999_999);
        assertEquals(800, low.nextDelayMs());
        assertTrue(high.nextDelayMs() <= 1_200);              // +20 % after rounding
    }

    @Test public void neverOverflowsAfterManyFailures() {
        Backoff b = new Backoff(1_000, 30_000, () -> 0.5);
        for (int i = 0; i < 1_000; i++) assertTrue(b.nextDelayMs() <= 30_000);
    }

    @Test public void rejectsInvalidSettings() {
        assertThrows(IllegalArgumentException.class, () -> new Backoff(0, 10, () -> 0.5));
        assertThrows(IllegalArgumentException.class, () -> new Backoff(10, 5, () -> 0.5));
    }
}