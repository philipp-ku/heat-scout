package de.myheatplan.usecases.search;

/**
 * Maximum distance in metres between a point and its nearest address (US-206).
 *
 * @param metres finite, above 0 and at most 200; the upper bound guards against large scans
 */
public record NearestAddressDistance(double metres) {

    private static final double MAX_METRES = 200.0;

    public NearestAddressDistance {
        if (!Double.isFinite(metres) || metres <= 0 || metres > MAX_METRES) {
            throw new IllegalArgumentException(
                    "nearest address distance must be above 0 and at most " + MAX_METRES + " metres");
        }
    }
}
