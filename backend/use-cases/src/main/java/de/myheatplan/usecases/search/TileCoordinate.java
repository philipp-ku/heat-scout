package de.myheatplan.usecases.search;

/**
 * Position of a map tile in the XYZ grid, which has {@code 2^zoom} tiles per side. Only the zoom range in which the
 * heat supply areas are served is allowed (#75, decision 3).
 */
public record TileCoordinate(int zoom, int x, int y) {

    /** Below this zoom level the areas are not shown. */
    public static final int MIN_ZOOM = 9;

    /** Above this zoom level the map enlarges the tiles of this level. */
    public static final int MAX_ZOOM = 14;

    /**
     * Checks the coordinate; the messages contain no values, because they can show where a user looks.
     *
     * @throws IllegalArgumentException if the zoom is outside the range or the position outside the grid
     */
    public TileCoordinate {
        if (zoom < MIN_ZOOM || zoom > MAX_ZOOM) {
            throw new IllegalArgumentException("zoom must be between " + MIN_ZOOM + " and " + MAX_ZOOM);
        }
        int tilesPerSide = 1 << zoom;
        if (x < 0 || x >= tilesPerSide || y < 0 || y >= tilesPerSide) {
            throw new IllegalArgumentException("x and y must be inside the grid of the zoom level");
        }
    }
}
