package am.ufar.flock.building;

/** Kind of place a graph node represents. The JSON uses the lower-case names. */
public enum NodeType {
    ROOM, CORRIDOR, STAIRS, EXIT;

    /** @throws BuildingFormatException for an unknown type (never guess on safety data) */
    static NodeType fromJson(String value) throws BuildingFormatException {
        switch (value) {
            case "room": return ROOM;
            case "corridor": return CORRIDOR;
            case "stairs": return STAIRS;
            case "exit": return EXIT;
            default: throw new BuildingFormatException("unknown node type: " + value);
        }
    }
}