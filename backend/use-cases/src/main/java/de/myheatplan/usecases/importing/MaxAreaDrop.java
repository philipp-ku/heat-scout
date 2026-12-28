package de.myheatplan.usecases.importing;

/**
 * Largest drop in the number of areas that an import run may show against the active version of its data
 * set (US-106, #59): a run is implausible if it reads fewer than {@code (100 - percent) %} of the active areas.
 *
 * @param percent the largest acceptable drop in whole percent, from 0 to 100
 */
public record MaxAreaDrop(int percent) {

    /** The drop accepted when nothing else is configured. */
    public static final int DEFAULT_PERCENT = 20;

    private static final int HUNDRED_PERCENT = 100;

    public MaxAreaDrop {
        if (percent < 0 || percent > HUNDRED_PERCENT) {
            throw new IllegalArgumentException("percent must be between 0 and 100, but was " + percent);
        }
    }

    /** Returns the smallest share of the active areas, in whole percent, that a plausible run reads. */
    public int minimumSharePercent() {
        return HUNDRED_PERCENT - percent;
    }

    /**
     * Checks a run against the active version; the arithmetic is exact and cannot overflow.
     *
     * @param activeCount number of areas of the active version
     * @param newCount number of areas the run has read
     * @return whether the run read fewer than {@code (100 - percent) %} of the active areas
     */
    public boolean isImplausible(int activeCount, int newCount) {
        return (long) newCount * HUNDRED_PERCENT < (long) activeCount * minimumSharePercent();
    }
}
