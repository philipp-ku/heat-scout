package de.myheatplan.domain.shared.buildingcheck;

/**
 * Shares of the buildings of an area per heating type in whole percent, each from 0 to 100. They are kept as the source
 * gives them, so rounded shares may add up to slightly more or less than 100.
 *
 * @param heatNetworkPercent share of the buildings connected to a heat network
 * @param electricPercent share of the buildings heated with electricity
 * @param biogenicPercent share of the buildings heated with biogenic fuels
 * @param fossilPercent share of the buildings heated with fossil fuels
 * @param unknownPercent share of the buildings whose heating type the source does not know
 */
public record HeatingShares(
        int heatNetworkPercent, int electricPercent, int biogenicPercent, int fossilPercent, int unknownPercent) {

    private static final int MAX_PERCENT = 100;

    public HeatingShares {
        requirePercent(heatNetworkPercent, "heatNetworkPercent");
        requirePercent(electricPercent, "electricPercent");
        requirePercent(biogenicPercent, "biogenicPercent");
        requirePercent(fossilPercent, "fossilPercent");
        requirePercent(unknownPercent, "unknownPercent");
    }

    private static void requirePercent(int share, String name) {
        if (share < 0 || share > MAX_PERCENT) {
            throw new IllegalArgumentException(name + " must be from 0 to 100 but was " + share);
        }
    }
}
