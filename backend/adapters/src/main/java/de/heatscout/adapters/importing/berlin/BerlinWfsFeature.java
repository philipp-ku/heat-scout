package de.heatscout.adapters.importing.berlin;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.locationtech.jts.geom.MultiPolygon;

/**
 * One feature of a layer of the Berlin heat planning WFS, as found in the source.
 *
 * @param areaKey value of the source attribute {@code schl5}
 * @param values simple source attributes by name; absent attributes are not contained
 * @param geometry geometry in EPSG:25833; empty for layers fetched without geometry
 */
public record BerlinWfsFeature(String areaKey, Map<String, String> values, Optional<MultiPolygon> geometry) {

    public BerlinWfsFeature {
        Objects.requireNonNull(areaKey, "areaKey must not be null");
        Objects.requireNonNull(values, "values must not be null");
        Objects.requireNonNull(geometry, "geometry must not be null");
        if (areaKey.isBlank()) {
            throw new IllegalArgumentException("areaKey must not be blank but was '" + areaKey + "'");
        }
        values = Map.copyOf(values);
    }

    /** Returns the value of the given source attribute, or empty if the attribute was absent. */
    public Optional<String> value(String attributeName) {
        return Optional.ofNullable(values.get(attributeName));
    }
}
