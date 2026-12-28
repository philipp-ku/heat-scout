package de.myheatplan.adapters.shared.web;

import de.myheatplan.usecases.shared.LookupLocation;
import java.util.List;
import java.util.Objects;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.locationtech.jts.io.WKBWriter;

/**
 * Maps the GeoJSON location of a request to the geometry-neutral lookup location (R-005). Only a {@code Point} with
 * two finite numbers in the WGS 84 ranges is accepted for now. Error messages never contain the values (NFR-001,
 * NFR-002).
 */
public final class LookupLocationMapper {

    private static final String POINT = "Point";
    private static final int WGS84_SRID = 4326;
    private static final double MAX_LONGITUDE = 180.0;
    private static final double MAX_LATITUDE = 90.0;

    private final GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), WGS84_SRID);

    /**
     * Returns the location as WKB in EPSG:4326.
     *
     * @throws InvalidLocationException if the location is missing or not a valid point
     */
    public LookupLocation toLookupLocation(GeoJsonGeometry location) {
        requirePoint(location);
        List<Double> coordinates = location.coordinates();
        requireLongitudeAndLatitude(coordinates);
        Coordinate coordinate = new Coordinate(coordinates.get(0), coordinates.get(1));
        return new LookupLocation(new WKBWriter().write(geometryFactory.createPoint(coordinate)));
    }

    private static void requirePoint(GeoJsonGeometry location) {
        if (location == null) {
            throw new InvalidLocationException("location must be given");
        }
        if (!POINT.equals(location.type())) {
            throw new InvalidLocationException("location must be a GeoJSON geometry of type Point");
        }
    }

    private static void requireLongitudeAndLatitude(List<Double> coordinates) {
        if (coordinates == null
                || coordinates.size() != 2
                || coordinates.stream().anyMatch(Objects::isNull)) {
            throw new InvalidLocationException("Point coordinates must be exactly two numbers");
        }
        if (!isWithin(coordinates.get(0), MAX_LONGITUDE) || !isWithin(coordinates.get(1), MAX_LATITUDE)) {
            throw new InvalidLocationException(
                    "Point coordinates must be a finite longitude and latitude in the WGS 84 ranges");
        }
    }

    private static boolean isWithin(double value, double maxAbsolute) {
        return Double.isFinite(value) && Math.abs(value) <= maxAbsolute;
    }
}
