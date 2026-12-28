package de.myheatplan.domain.shared;

/**
 * Point in WGS 84 (EPSG:4326, ADR-0005) in GeoJSON order. Exception messages never contain the coordinates, because
 * a location may identify a person (NFR-001).
 *
 * @param longitude finite, between -180 and 180 inclusive
 * @param latitude finite, between -90 and 90 inclusive
 */
public record Wgs84Point(double longitude, double latitude) {

    private static final double MAX_LONGITUDE = 180.0;
    private static final double MAX_LATITUDE = 90.0;

    public Wgs84Point {
        requireWithin(longitude, MAX_LONGITUDE, "longitude");
        requireWithin(latitude, MAX_LATITUDE, "latitude");
    }

    private static void requireWithin(double value, double maxAbsolute, String name) {
        if (!Double.isFinite(value) || Math.abs(value) > maxAbsolute) {
            throw new IllegalArgumentException(
                    name + " must be finite and between -" + maxAbsolute + " and " + maxAbsolute);
        }
    }
}
