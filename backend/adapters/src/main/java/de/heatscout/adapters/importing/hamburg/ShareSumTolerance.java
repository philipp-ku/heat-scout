package de.heatscout.adapters.importing.hamburg;

/** STUB of #110: without validation, so that the tests compile. */
public record ShareSumTolerance(double percentagePoints) {

    public boolean accepts(int sum) {
        throw new UnsupportedOperationException("STUB of #110");
    }
}
