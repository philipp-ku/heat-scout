package de.heatscout.adapters.search.postgis;

import de.heatscout.usecases.search.HeatSupplyTile;
import de.heatscout.usecases.search.HeatSupplyTiles;
import de.heatscout.usecases.search.TileCoordinate;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Creates the heat supply tiles in PostGIS (ADR-0006). The areas are found through the index in EPSG:4326 and
 * transformed to Web Mercator for the tile (ADR-0005). Tile and version come from one statement, so they belong to the
 * same data even if the active version switches meanwhile.
 */
public final class JdbcHeatSupplyTiles implements HeatSupplyTiles {

    /**
     * Number of the tile format, part of the version. Raise it whenever the same data gives other tiles, e.g. after a
     * change of the properties; otherwise browsers keep the old tiles for up to a year.
     */
    private static final int TILE_FORMAT = 1;

    /** Tile units per side. */
    private static final int EXTENT = 4096;

    /** Tile units around the tile that are included, so that outlines are not visible at the tile edges. */
    private static final int BUFFER = 64;

    /**
     * One row with the version: a hash over the tile format and the active data versions with heat supply areas. The
     * epoch does not depend on the time zone of the session.
     */
    private static final String VERSION_QUERY = """
            SELECT left(md5(concat_ws(',', %d, string_agg(
                     concat_ws(':', v.id, extract(epoch FROM v.activated_at)), ',' ORDER BY v.id))), 12) AS version
            FROM data_version v
            WHERE v.status = 'ACTIVE'
              AND EXISTS (SELECT 1 FROM heat_supply_area a WHERE a.data_version_id = v.id)
            """.formatted(TILE_FORMAT);

    /** {@code ST_AsMVTGeom} returns NULL for areas that are too small to draw or lie outside the buffer. */
    private static final String TILE_QUERY =
            """
            WITH current_version AS (%1$s),
            tile AS (
              SELECT ST_TileEnvelope(:zoom, :x, :y) AS bounds,
                     ST_Transform(ST_TileEnvelope(:zoom, :x, :y, margin => %4$d.0 / %3$d), 4326) AS search_bounds),
            feature AS (
              SELECT ST_AsMVTGeom(ST_Transform(a.geom, 3857), t.bounds, %3$d, %4$d, true) AS geom,
                     a.city AS %5$s, outlook.*
              FROM tile t
              JOIN heat_supply_area a ON a.geom && t.search_bounds
              JOIN data_version v ON v.id = a.data_version_id AND v.status = 'ACTIVE'
              CROSS JOIN LATERAL (
                SELECT %6$s
                FROM supply_statement s
                WHERE s.area_id = a.id) outlook)
            SELECT version,
                   (SELECT ST_AsMVT(feature, '%2$s', %3$d, 'geom') FROM feature WHERE geom IS NOT NULL) AS content
            FROM current_version
            """.formatted(VERSION_QUERY, HeatSupplyTile.LAYER, EXTENT, BUFFER, HeatSupplyTile.CITY, outlookColumns());

    private final JdbcClient jdbcClient;

    public JdbcHeatSupplyTiles(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public String currentVersion() {
        return jdbcClient.sql(VERSION_QUERY).query(String.class).single();
    }

    @Override
    public HeatSupplyTile tileAt(TileCoordinate coordinate) {
        return jdbcClient
                .sql(TILE_QUERY)
                .param("zoom", coordinate.zoom())
                .param("x", coordinate.x())
                .param("y", coordinate.y())
                .query((row, rowNumber) -> new HeatSupplyTile(row.getString("version"), row.getBytes("content")))
                .single();
    }

    /** Turns the statements of an area, one row per year, into one row with columns per year. */
    private static String outlookColumns() {
        return HeatSupplyTile.YEARS.stream()
                .map(year -> String.join(
                        ", ",
                        columnOfYear("category", HeatSupplyTile.CATEGORY_PREFIX, year),
                        columnOfYear("expected_from", HeatSupplyTile.EXPECTED_FROM_PREFIX, year),
                        columnOfYear("expected_until", HeatSupplyTile.EXPECTED_UNTIL_PREFIX, year)))
                .collect(Collectors.joining(", "));
    }

    private static String columnOfYear(String column, String propertyPrefix, int year) {
        return "max(s.%1$s) FILTER (WHERE s.reference_year = %3$d) AS %2$s%3$d".formatted(column, propertyPrefix, year);
    }
}
