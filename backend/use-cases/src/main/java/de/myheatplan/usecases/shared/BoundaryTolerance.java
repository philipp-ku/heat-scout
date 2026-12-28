package de.myheatplan.usecases.shared;

/**
 * Distance in metres within which areas around the location of a lookup are considered (Q-005).
 *
 * @param metres finite, between 0 and 50 inclusive; the upper bound guards against large scans
 */
public record BoundaryTolerance(double metres) {

    private static final double MAX_METRES = 50.0;

    public BoundaryTolerance {
        if (!Double.isFinite(metres) || metres < 0 || metres > MAX_METRES) {
            throw new IllegalArgumentException("boundary tolerance must be between 0 and " + MAX_METRES + " metres");
        }
    }
}
