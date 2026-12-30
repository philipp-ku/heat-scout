package de.myheatplan.domain.buildingcheck;

/** The compass directions a roof side can face, each 45° wide and clockwise from north (US-308, ADR-0017). */
public enum CompassDirection {
    NORTH,
    NORTH_EAST,
    EAST,
    SOUTH_EAST,
    SOUTH,
    SOUTH_WEST,
    WEST,
    NORTH_WEST;

    private static final double FULL_CIRCLE_DEGREES = 360;
    private static final double WIDTH_DEGREES = 45;

    /**
     * Returns the direction that contains an angle; each direction includes its lower limit.
     *
     * @param degrees angle from 0° (north) clockwise to below 360°
     */
    public static CompassDirection of(double degrees) {
        if (!(degrees >= 0 && degrees < FULL_CIRCLE_DEGREES)) {
            throw new IllegalArgumentException("degrees must be from 0 to below 360 but was " + degrees);
        }
        int sector = (int) ((degrees + WIDTH_DEGREES / 2) / WIDTH_DEGREES);
        return values()[sector % values().length];
    }
}
