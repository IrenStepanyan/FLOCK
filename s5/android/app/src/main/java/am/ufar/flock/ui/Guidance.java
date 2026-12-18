package am.ufar.flock.ui;

/** What the arrow screen shows: next landmark, distance, exit, ETA and arrow angle (immutable). */
public final class Guidance {
    private final String nextName;
    private final int metres;
    private final String exitName;
    private final int etaSeconds;
    private final double arrowDegrees;

    /**
     * @param arrowDegrees clockwise from "up" on the building plan; normalised to [0, 360)
     * @throws IllegalArgumentException for missing names, negative distances/times or a non-finite angle
     */
    public Guidance(String nextName, int metres, String exitName, int etaSeconds, double arrowDegrees) {
        if (nextName == null || nextName.isEmpty() || exitName == null || exitName.isEmpty()) {
            throw new IllegalArgumentException("names are required");
        }
        if (metres < 0 || etaSeconds < 0) throw new IllegalArgumentException("negative distance or time");
        if (Double.isNaN(arrowDegrees) || Double.isInfinite(arrowDegrees)) {
            throw new IllegalArgumentException("angle must be finite");
        }
        this.nextName = nextName;
        this.metres = metres;
        this.exitName = exitName;
        this.etaSeconds = etaSeconds;
        this.arrowDegrees = normalise(arrowDegrees);
    }

    /**
     * Arrow angle for walking from (fromX, fromY) to (toX, toY) on the plan.
     * Plan coordinates grow right (x) and DOWN (y), like screen pixels; 0 deg = up, 90 deg = right.
     */
    public static double arrowDegrees(double fromX, double fromY, double toX, double toY) {
        double degrees = Math.toDegrees(Math.atan2(toX - fromX, fromY - toY));
        return normalise(degrees);
    }

    static double normalise(double degrees) {
        double d = degrees % 360.0;
        return d < 0 ? d + 360.0 : d;
    }

    public String nextName() { return nextName; }

    public int metres() { return metres; }

    public String exitName() { return exitName; }

    public int etaSeconds() { return etaSeconds; }

    public double arrowDegrees() { return arrowDegrees; }
}