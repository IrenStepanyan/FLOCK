package am.ufar.flock.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class GuidanceTest {
    private static final double EPS = 1e-9;

    @Test public void arrowPointsTheRightWayOnThePlan() {
        // plan y grows DOWN, like the screen
        assertEquals(0, Guidance.arrowDegrees(100, 100, 100, 50), EPS);     // up
        assertEquals(90, Guidance.arrowDegrees(100, 100, 150, 100), EPS);   // right
        assertEquals(180, Guidance.arrowDegrees(100, 100, 100, 150), EPS);  // down
        assertEquals(270, Guidance.arrowDegrees(100, 100, 50, 100), EPS);   // left
        assertEquals(45, Guidance.arrowDegrees(0, 0, 10, -10), EPS);        // up-right
    }

    @Test public void anglesAreNormalised() {
        assertEquals(270, new Guidance("A", 1, "E", 1, -90).arrowDegrees(), EPS);
        assertEquals(10, new Guidance("A", 1, "E", 1, 730).arrowDegrees(), EPS);
    }

    @Test public void rejectsInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> new Guidance("", 1, "E", 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Guidance("A", -1, "E", 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Guidance("A", 1, "E", -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Guidance("A", 1, "E", 1, Double.NaN));
    }
}