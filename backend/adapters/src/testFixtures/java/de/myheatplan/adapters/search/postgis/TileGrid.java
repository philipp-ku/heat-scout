package de.myheatplan.adapters.search.postgis;

import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Test support: one tile of the XYZ grid in Web Mercator with 4096 units per side (#75, ADR-0006). It converts
 * between EPSG:4326 and tile units with the published formulas of the grid, independently of PostGIS. Units count
 * from the north-west corner, x to the east and y to the south; values outside 0–4096 lie outside the tile. Not
 * production code.
 */
public record TileGrid(int zoom, int x, int y) {

    public static final int EXTENT = 4096;

    /** The tile that contains the point in EPSG:4326. */
    public static TileGrid containing(double longitude, double latitude, int zoom) {
        return new TileGrid(zoom, (int) Math.floor(gridX(longitude) * tilesPerSide(zoom)), (int)
                Math.floor(gridY(latitude) * tilesPerSide(zoom)));
    }

    /** Horizontal position of a longitude in units of this tile. */
    public double unitX(double longitude) {
        return (gridX(longitude) * tilesPerSide(zoom) - x) * EXTENT;
    }

    /** Vertical position of a latitude in units of this tile. */
    public double unitY(double latitude) {
        return (gridY(latitude) * tilesPerSide(zoom) - y) * EXTENT;
    }

    /** WKT polygon in EPSG:4326 of a rectangle given in units of this tile. */
    public String rectangle(double minX, double minY, double maxX, double maxY) {
        return "POLYGON(" + ring(minX, minY, maxX, maxY) + ")";
    }

    /** WKT ring in EPSG:4326, in parentheses, of a rectangle given in units of this tile. */
    public String ring(double minX, double minY, double maxX, double maxY) {
        return Stream.of(point(minX, minY), point(maxX, minY), point(maxX, maxY), point(minX, maxY), point(minX, minY))
                .collect(Collectors.joining(", ", "(", ")"));
    }

    private String point(double unitX, double unitY) {
        double longitude = (x + unitX / EXTENT) / tilesPerSide(zoom) * 360 - 180;
        double mercatorY = Math.PI * (1 - 2 * (y + unitY / EXTENT) / tilesPerSide(zoom));
        double latitude = Math.toDegrees(Math.atan(Math.sinh(mercatorY)));
        return String.format(Locale.ROOT, "%.12f %.12f", longitude, latitude);
    }

    private static double gridX(double longitude) {
        return (longitude + 180) / 360;
    }

    private static double gridY(double latitude) {
        double radians = Math.toRadians(latitude);
        return (1 - Math.log(Math.tan(radians) + 1 / Math.cos(radians)) / Math.PI) / 2;
    }

    private static double tilesPerSide(int zoom) {
        return Math.pow(2, zoom);
    }
}
