package de.myheatplan.adapters.importing.wfs;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.locationtech.jts.geom.Geometry;

/**
 * One feature of a WFS layer, as found in the source.
 *
 * @param areaKey value of the source attribute that identifies the feature, e.g. an area or an address
 * @param values simple source attributes by name; absent attributes are not contained
 * @param geometry geometry in the CRS of the source, a multi polygon for areas and a point for addresses; empty for
 *     layers fetched without geometry
 */
public record WfsFeature(String areaKey, Map<String, String> values, Optional<Geometry> geometry) {

    public WfsFeature {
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
