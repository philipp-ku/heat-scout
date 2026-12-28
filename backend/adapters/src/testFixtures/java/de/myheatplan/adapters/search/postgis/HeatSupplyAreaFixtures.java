package de.myheatplan.adapters.search.postgis;

import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Year;
import java.util.Locale;
import java.util.Optional;
import javax.sql.DataSource;

/**
 * Test support: writes data versions, heat supply areas and their statements into the MyHeatPlan schema through
 * plain JDBC. Geometries are given as WKT in the source CRS (EPSG:25833 for Berlin, EPSG:25832 for Hamburg) and
 * transformed to EPSG:4326 with {@code ST_Transform}, as the import does (ADR-0005). Lookup locations are
 * transformed the same way, so a point "1 m outside an edge" is measured in the source CRS. Not production code.
 */
public final class HeatSupplyAreaFixtures {

    public static final int BERLIN_SRID = 25833;
    public static final int HAMBURG_SRID = 25832;
    public static final int WGS84_SRID = 4326;

    private static final String INSERT_VERSION = """
            INSERT INTO data_version (source_id, data_set, status, activated_at, license_id, license_name, license_url,
                                      data_date, data_date_kind)
            VALUES (?, ?, ?, CASE WHEN ? = 'ACTIVE' THEN now() END, 'dl-de/zero-2-0',
                    'Datenlizenz Deutschland – Zero – Version 2.0', 'https://www.govdata.de/dl-de/zero-2-0',
                    DATE '2026-12-18', 'IMPORT_DATE')
            RETURNING id
            """;

    private static final String INSERT_AREA = """
            INSERT INTO heat_supply_area (data_version_id, city, area_key, geom)
            VALUES (?, ?, ?, ST_Multi(ST_Transform(ST_GeomFromText(?, ?), 4326)))
            RETURNING id
            """;

    private static final String INSERT_STATEMENT = """
            INSERT INTO supply_statement (area_id, kind, reference_year, category, qualifier,
                                          expected_from, expected_until, network_kind)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String POINT_IN_WGS84 =
            "SELECT ST_Transform(ST_SetSRID(ST_MakePoint(?, ?), ?), 4326) AS point";

    private final DataSource dataSource;

    public HeatSupplyAreaFixtures(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Deletes all data versions with their areas and statements. */
    public void deleteAll() {
        execute("TRUNCATE data_version RESTART IDENTITY CASCADE");
    }

    /** Inserts a heat supply data version of the given source with status {@code IMPORTING}, {@code ACTIVE}, … */
    public long insertVersion(String sourceId, String status) {
        return insertVersion(sourceId, "HEAT_SUPPLY_AREAS", status);
    }

    /** Inserts a data version of the given data set of the source with status {@code IMPORTING}, {@code ACTIVE}, … */
    long insertVersion(String sourceId, String dataSet, String status) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(INSERT_VERSION)) {
            statement.setString(1, sourceId);
            statement.setString(2, dataSet);
            statement.setString(3, status);
            statement.setString(4, status);
            return singleLong(statement);
        } catch (SQLException e) {
            throw new IllegalStateException("could not insert a data version", e);
        }
    }

    /** Changes the status of a data version, e.g. to switch the active version. */
    public void setStatus(long versionId, String status) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement("UPDATE data_version SET status = ? WHERE id = ?")) {
            statement.setString(1, status);
            statement.setLong(2, versionId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("could not change the status of data version " + versionId, e);
        }
    }

    /**
     * Inserts the area with all its statements into the given version; the source id of the area is not stored,
     * it comes from the data version.
     *
     * @param wkt polygon or multipolygon in the CRS {@code srid}
     */
    public long insertArea(long versionId, HeatSupplyArea area, String wkt, int srid) {
        try (Connection connection = dataSource.getConnection()) {
            long areaId = insertAreaRow(connection, versionId, area, wkt, srid);
            insertStatements(connection, areaId, area);
            return areaId;
        } catch (SQLException e) {
            throw new IllegalStateException("could not insert area " + area.sourceRef(), e);
        }
    }

    /** WKB (EPSG:4326) of the point with the given coordinates in the CRS {@code srid}. */
    public byte[] pointWkb(double x, double y, int srid) {
        return queryPoint(
                "SELECT ST_AsBinary(point) FROM (" + POINT_IN_WGS84 + ") AS p", x, y, srid, row -> row.getBytes(1));
    }

    /** Longitude and latitude (EPSG:4326) of the point with the given coordinates in the CRS {@code srid}. */
    public Wgs84Point toWgs84(double x, double y, int srid) {
        return queryPoint(
                "SELECT ST_X(point), ST_Y(point) FROM (" + POINT_IN_WGS84 + ") AS p",
                x,
                y,
                srid,
                row -> new Wgs84Point(row.getDouble(1), row.getDouble(2)));
    }

    /** WKT of an axis-parallel rectangle. */
    public static String rectangle(double minX, double minY, double maxX, double maxY) {
        return String.format(
                Locale.ROOT,
                "POLYGON((%1$s %2$s, %3$s %2$s, %3$s %4$s, %1$s %4$s, %1$s %2$s))",
                minX,
                minY,
                maxX,
                maxY);
    }

    /** WKT of an axis-parallel square with its lower left corner at ({@code minX}, {@code minY}). */
    public static String square(double minX, double minY, double side) {
        return rectangle(minX, minY, minX + side, minY + side);
    }

    private static long insertAreaRow(Connection connection, long versionId, HeatSupplyArea area, String wkt, int srid)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_AREA)) {
            statement.setLong(1, versionId);
            statement.setString(2, area.city().name());
            statement.setString(3, area.sourceRef().areaKey());
            statement.setString(4, wkt);
            statement.setInt(5, srid);
            return singleLong(statement);
        }
    }

    private static void insertStatements(Connection connection, long areaId, HeatSupplyArea area) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_STATEMENT)) {
            for (SupplyStatement supply : area.outlook()) {
                statement.setLong(1, areaId);
                statement.setString(2, supply.kind().name());
                statement.setInt(3, supply.referenceYear().getValue());
                statement.setString(4, supply.category().name());
                setNullable(statement, 5, supply.qualifier().map(Enum::name), Types.VARCHAR);
                setNullable(
                        statement,
                        6,
                        supply.expectedPeriod().flatMap(ExpectedPeriod::from).map(Year::getValue),
                        Types.SMALLINT);
                setNullable(
                        statement,
                        7,
                        supply.expectedPeriod().flatMap(ExpectedPeriod::until).map(Year::getValue),
                        Types.SMALLINT);
                setNullable(statement, 8, supply.networkKind().map(Enum::name), Types.VARCHAR);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private static void setNullable(PreparedStatement statement, int index, Optional<?> value, int sqlType)
            throws SQLException {
        if (value.isPresent()) {
            statement.setObject(index, value.get(), sqlType);
        } else {
            statement.setNull(index, sqlType);
        }
    }

    private <T> T queryPoint(String sql, double x, double y, int srid, RowReader<T> reader) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setDouble(1, x);
            statement.setDouble(2, y);
            statement.setInt(3, srid);
            try (ResultSet row = statement.executeQuery()) {
                row.next();
                return reader.read(row);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("could not transform a point", e);
        }
    }

    private void execute(String sql) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.execute();
        } catch (SQLException e) {
            throw new IllegalStateException("could not execute " + sql, e);
        }
    }

    private static long singleLong(PreparedStatement statement) throws SQLException {
        try (ResultSet row = statement.executeQuery()) {
            row.next();
            return row.getLong(1);
        }
    }

    /** A point in EPSG:4326 in GeoJSON order. */
    public record Wgs84Point(double longitude, double latitude) {}

    @FunctionalInterface
    private interface RowReader<T> {
        T read(ResultSet row) throws SQLException;
    }
}
