package de.myheatplan.domain.search;

import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import java.util.Objects;

/**
 * Area that contains the location of a lookup or lies within the boundary tolerance (Q-005).
 *
 * @param area the area with its full outlook
 * @param containsLocation whether the area contains the location, including its boundary
 * @param distanceMetres distance between area and location in metres; 0 if the area contains the location
 */
public record AreaCandidate(HeatSupplyArea area, boolean containsLocation, double distanceMetres) {

    public AreaCandidate {
        Objects.requireNonNull(area, "area must not be null");
        requireValidDistance(containsLocation, distanceMetres);
    }

    private static void requireValidDistance(boolean containsLocation, double distanceMetres) {
        if (!Double.isFinite(distanceMetres) || distanceMetres < 0) {
            throw new IllegalArgumentException("distance must be finite and not negative");
        }
        if (containsLocation && distanceMetres > 0) {
            throw new IllegalArgumentException("an area containing the location must have distance 0");
        }
    }
}
