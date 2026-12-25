package de.heatscout.domain.shared.buildingcheck;

/** STUB of #110: without validation, so that the tests compile. */
public record HeatingShares(
        int heatNetworkPercent, int electricPercent, int biogenicPercent, int fossilPercent, int unknownPercent) {}
