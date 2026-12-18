package am.ufar.flock.building;

/** Small hand-made buildings for tests (independent of the real building files). */
public final class TestBuildings {
    private TestBuildings() {}

    /**
     * Room A --10 m-- Hall --5 m-- EXIT        (0.1 m per pixel)
     *                  |
     *               Stairs --3 m-- EXIT 2
     */
    public static String json(String live) {
        return "{"
                + "\"building_id\":\"test_tower\",\"name\":\"Test Tower\",\"meters_per_px\":0.1,"
                + "\"beacon_uuid\":\"F10C0000-0000-4000-8000-000000000003\","
                + "\"nodes\":["
                + "{\"id\":0,\"name\":\"Room A\",\"type\":\"room\",\"x\":0,\"y\":0,\"floor\":3},"
                + "{\"id\":1,\"name\":\"Hall\",\"type\":\"corridor\",\"x\":100,\"y\":0,\"floor\":3},"
                + "{\"id\":2,\"name\":\"EXIT\",\"type\":\"exit\",\"x\":100,\"y\":50,\"floor\":3},"
                + "{\"id\":3,\"name\":\"Stairs\",\"type\":\"stairs\",\"x\":100,\"y\":-40,\"floor\":3},"
                + "{\"id\":4,\"name\":\"EXIT 2\",\"type\":\"exit\",\"x\":130,\"y\":-40,\"floor\":3}],"
                + "\"edges\":[{\"u\":0,\"v\":1},{\"u\":1,\"v\":2},{\"u\":1,\"v\":3},{\"u\":3,\"v\":4}],"
                + "\"beacons\":[{\"major\":3,\"minor\":0,\"node\":0},{\"major\":3,\"minor\":1,\"node\":1}]"
                + (live == null ? "" : ",\"live\":" + live)
                + "}";
    }

    public static String json() { return json(null); }
}