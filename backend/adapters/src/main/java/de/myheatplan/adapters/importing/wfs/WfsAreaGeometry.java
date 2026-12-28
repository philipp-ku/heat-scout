package de.myheatplan.adapters.importing.wfs;

import de.myheatplan.usecases.importing.AreaGeometry;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.util.Optional;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.WKBWriter;
import org.locationtech.jts.operation.valid.IsValidOp;

/**
 * Geometry of an area feature as passed on to the storage. An invalid geometry is passed on unchanged and reported
 * as anomaly; it is repaired at storage (ADR-0005).
 *
 * @param areaGeometry the geometry as 2D WKB in the CRS of the source
 * @param anomaly the validation message if the geometry is invalid
 */
public record WfsAreaGeometry(AreaGeometry areaGeometry, Optional<SourceAnomaly> anomaly) {

    private static final int DIMENSIONS = 2;

    /**
     * Converts and validates the geometry of the given feature.
     *
     * @param srid EPSG code of the source geometries
     * @throws HeatSupplySourceException if the feature has no multi polygon geometry
     */
    public static WfsAreaGeometry of(WfsFeature feature, int srid) {
        MultiPolygon geometry = multiPolygonOf(feature);
        return new WfsAreaGeometry(
                new AreaGeometry(new WKBWriter(DIMENSIONS).write(geometry), srid),
                invalidGeometry(feature.areaKey(), geometry));
    }

    private static MultiPolygon multiPolygonOf(WfsFeature feature) {
        return feature.geometry()
                .filter(MultiPolygon.class::isInstance)
                .map(MultiPolygon.class::cast)
                .orElseThrow(
                        () -> new HeatSupplySourceException("area " + feature.areaKey() + " has no polygon geometry"));
    }

    private static Optional<SourceAnomaly> invalidGeometry(String areaKey, MultiPolygon geometry) {
        return Optional.ofNullable(new IsValidOp(geometry).getValidationError())
                .map(error -> new SourceAnomaly(areaKey, SourceAnomaly.GEOMETRY_FIELD, error.getMessage()));
    }
}
