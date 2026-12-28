package de.myheatplan.adapters.search.postgis;

import de.myheatplan.domain.search.AreaCandidate;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import de.myheatplan.usecases.search.HeatSupplyAreaCandidates;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Year;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Finds the heat supply areas of the active data versions around a location in PostGIS (Q-005, ADR-0005). "Contains"
 * is planar in EPSG:4326, including the boundary; distances are metres on the spheroid (geography) and use the
 * geography index. One statement, so the result is one snapshot even if the active version switches meanwhile.
 */
public final class JdbcHeatSupplyAreaCandidates implements HeatSupplyAreaCandidates {

    /** {@code OR ST_Intersects} keeps a location exactly on an edge at tolerance 0. */
    private static final String CANDIDATES = """
            WITH location AS (SELECT ST_GeomFromWKB(:wkb, 4326) AS geom),
            candidate AS (
              SELECT a.id, v.source_id, a.city, a.area_key,
                     ST_Intersects(a.geom, l.geom) AS contains_location,
                     CASE WHEN ST_Intersects(a.geom, l.geom) THEN 0
                          ELSE ST_Distance(a.geom::geography, l.geom::geography) END AS distance_m
              FROM heat_supply_area a
              JOIN data_version v ON v.id = a.data_version_id AND v.status = 'ACTIVE'
              CROSS JOIN location l
              WHERE ST_Intersects(a.geom, l.geom)
                 OR ST_DWithin(a.geom::geography, l.geom::geography, :toleranceMetres))
            SELECT c.*, s.kind, s.reference_year, s.category, s.qualifier,
                   s.expected_from, s.expected_until, s.network_kind
            FROM candidate c JOIN supply_statement s ON s.area_id = c.id
            ORDER BY c.source_id, c.area_key, s.reference_year, s.kind
            """;

    private final JdbcClient jdbcClient;

    public JdbcHeatSupplyAreaCandidates(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<AreaCandidate> within(LookupLocation location, BoundaryTolerance tolerance) {
        List<CandidateRow> rows = jdbcClient
                .sql(CANDIDATES)
                .param("wkb", location.wkb())
                .param("toleranceMetres", tolerance.metres())
                .query((resultSet, rowNumber) -> toRow(resultSet))
                .list();
        Map<Long, List<CandidateRow>> rowsByArea = rows.stream()
                .collect(Collectors.groupingBy(CandidateRow::areaId, LinkedHashMap::new, Collectors.toList()));
        return rowsByArea.values().stream()
                .map(JdbcHeatSupplyAreaCandidates::toCandidate)
                .toList();
    }

    private static AreaCandidate toCandidate(List<CandidateRow> rowsOfArea) {
        CandidateRow first = rowsOfArea.getFirst();
        HeatSupplyArea area = new HeatSupplyArea(
                first.city(),
                new SourceReference(first.sourceId(), first.areaKey()),
                rowsOfArea.stream().map(CandidateRow::statement).toList());
        return new AreaCandidate(area, first.containsLocation(), first.distanceMetres());
    }

    private static CandidateRow toRow(ResultSet row) throws SQLException {
        return new CandidateRow(
                row.getLong("id"),
                City.valueOf(row.getString("city")),
                row.getString("source_id"),
                row.getString("area_key"),
                row.getBoolean("contains_location"),
                row.getDouble("distance_m"),
                toStatement(row));
    }

    private static SupplyStatement toStatement(ResultSet row) throws SQLException {
        return new SupplyStatement(
                StatementKind.valueOf(row.getString("kind")),
                Year.of(row.getInt("reference_year")),
                HeatSupplyCategory.valueOf(row.getString("category")),
                optionalEnum(row, "qualifier", HeatSupplyQualifier::valueOf),
                expectedPeriod(optionalYear(row, "expected_from"), optionalYear(row, "expected_until")),
                optionalEnum(row, "network_kind", NetworkKind::valueOf));
    }

    private static Optional<ExpectedPeriod> expectedPeriod(Optional<Year> from, Optional<Year> until) {
        if (from.isEmpty() && until.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ExpectedPeriod(from, until));
    }

    private static <E extends Enum<E>> Optional<E> optionalEnum(
            ResultSet row, String column, Function<String, E> valueOf) throws SQLException {
        return Optional.ofNullable(row.getString(column)).map(valueOf);
    }

    private static Optional<Year> optionalYear(ResultSet row, String column) throws SQLException {
        int year = row.getInt(column);
        return row.wasNull() ? Optional.empty() : Optional.of(Year.of(year));
    }

    /** One row of the query: an area with one of its statements. */
    private record CandidateRow(
            long areaId,
            City city,
            String sourceId,
            String areaKey,
            boolean containsLocation,
            double distanceMetres,
            SupplyStatement statement) {}
}
