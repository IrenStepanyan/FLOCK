package am.ufar.flock.building;

/** Result of parsing: the immutable plan plus the hazards that were active when it was downloaded. */
public final class BuildingSnapshot {
    private final Building building;
    private final HazardState hazards;

    BuildingSnapshot(Building building, HazardState hazards) {
        this.building = building;
        this.hazards = hazards;
    }

    public Building building() { return building; }

    public HazardState hazards() { return hazards; }
}