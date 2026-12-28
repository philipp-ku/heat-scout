package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import java.util.Objects;

/**
 * Fact of an area that contains the location of a lookup or lies within the boundary tolerance (ADR-0015).
 *
 * @param fact the fact of the area; it may have no value
 * @param areaKey key of the area in the data source
 * @param containsLocation whether the area contains the location, including its boundary
 * @param distanceMetres distance between area and location in metres; 0 if the area contains the location
 * @param source source of the fact
 */
public record FactCandidate(
        BuildingCheckFact fact, String areaKey, boolean containsLocation, double distanceMetres, FactSource source) {

    public FactCandidate {
        Objects.requireNonNull(fact, "fact must not be null");
        Objects.requireNonNull(areaKey, "areaKey must not be null");
        Objects.requireNonNull(source, "source must not be null");
        if (areaKey.isBlank()) {
            throw new IllegalArgumentException("areaKey must not be blank but was '" + areaKey + "'");
        }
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
