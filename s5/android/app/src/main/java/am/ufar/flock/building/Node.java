package am.ufar.flock.building;

/** One place in the building graph: a room, corridor, staircase or exit (immutable). */
public final class Node {
    private final int id;
    private final String name;
    private final NodeType type;
    private final double x;
    private final double y;
    private final int floor;

    Node(int id, String name, NodeType type, double x, double y, int floor) {
        this.id = id;
        this.name = name;
        this.type = type;
        this.x = x;
        this.y = y;
        this.floor = floor;
    }

    public int id() { return id; }

    public String name() { return name; }

    public NodeType type() { return type; }

    /** Position on the plan, in plan pixels (used for the arrow direction). */
    public double x() { return x; }

    public double y() { return y; }

    public int floor() { return floor; }

    public boolean isExit() { return type == NodeType.EXIT; }

    @Override public String toString() { return name + " (#" + id + ")"; }
}