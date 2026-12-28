package de.myheatplan.adapters.importing.hamburg;

/**
 * How far the sum of the building shares of an area may be from 100 percent, for example because the source rounds
 * them.
 *
 * @param percentagePoints largest accepted difference in percentage points (0 to 5); 0 accepts only exactly 100
 */
public record ShareSumTolerance(double percentagePoints) {

    private static final int COMPLETE_SUM = 100;
    private static final double MAX_PERCENTAGE_POINTS = 5.0;

    public ShareSumTolerance {
        boolean inRange = percentagePoints >= 0 && percentagePoints <= MAX_PERCENTAGE_POINTS;
        if (!inRange) {
            throw new IllegalArgumentException("percentagePoints must be from 0 to 5 but was " + percentagePoints);
        }
    }

    /** Returns whether the sum differs from 100 by at most the tolerance. */
    public boolean accepts(int sum) {
        return Math.abs(sum - COMPLETE_SUM) <= percentagePoints;
    }
}
