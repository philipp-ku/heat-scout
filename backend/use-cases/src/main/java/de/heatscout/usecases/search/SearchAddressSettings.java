package de.heatscout.usecases.search;

/**
 * Settings of the address search.
 *
 * @param similarityThreshold minimum trigram similarity of a candidate, finite, between 0.1 and 1.0 inclusive
 * @param limit maximum number of returned addresses, between 1 and 20 inclusive
 * @param candidatePoolSize number of candidates the result is decided on (#84)
 */
// Stub for the tests of #84: candidatePoolSize is neither validated nor used yet.
public record SearchAddressSettings(double similarityThreshold, int limit, int candidatePoolSize) {

    private static final double MIN_THRESHOLD = 0.1;
    private static final double MAX_THRESHOLD = 1.0;
    private static final int MAX_LIMIT = 20;

    public SearchAddressSettings {
        if (!(similarityThreshold >= MIN_THRESHOLD && similarityThreshold <= MAX_THRESHOLD)) {
            throw new IllegalArgumentException(
                    "similarity threshold must be between " + MIN_THRESHOLD + " and " + MAX_THRESHOLD);
        }
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_LIMIT);
        }
    }
}
