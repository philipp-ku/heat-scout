package de.myheatplan.adapters.buildingcheck.postgis;

import de.myheatplan.domain.buildingcheck.FactCandidate;
import de.myheatplan.domain.buildingcheck.FactSource;
import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermission;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermissionType;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYield;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYieldClass;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpType;
import de.myheatplan.domain.shared.buildingcheck.HeatingMix;
import de.myheatplan.domain.shared.buildingcheck.HeatingShares;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarNote;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.buildingcheck.BuildingCheckCandidates;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;
import java.net.URI;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Finds the building check facts of the active data versions around a location in PostGIS (ADR-0005, ADR-0015).
 * "Contains" is planar in EPSG:4326, including the boundary, and uses the geometry index; distances are metres on the
 * spheroid (geography) and use the geography index. One statement for all facts of the city, so the result is one
 * snapshot even if an active version switches meanwhile.
 */
public final class JdbcBuildingCheckCandidates implements BuildingCheckCandidates {

    /**
     * Fewer metres than one degree of longitude or latitude has in Germany, so a tolerance in metres divided by it is
     * never too small in degrees.
     */
    private static final double MIN_METRES_PER_DEGREE = 50_000.0;

    /**
     * {@code OR ST_Intersects} keeps a location exactly on an edge at tolerance 0. The planar {@code ST_DWithin} only
     * saves time: it excludes distant areas before the exact distance on the spheroid, which takes about 200 ms for the
     * largest area of the geothermal permission (105,000 vertices). The roof sides are collected per found area with the
     * primary key of their table, so that an area stays one row; each side is an array of its four values.
     */
    private static final String CANDIDATES = """
            WITH location AS (SELECT ST_GeomFromWKB(:wkb, 4326) AS geom)
            SELECT a.kind, a.area_key,
                   ST_Intersects(a.geom, l.geom) AS contains_location,
                   CASE WHEN ST_Intersects(a.geom, l.geom) THEN 0
                        ELSE ST_Distance(a.geom::geography, l.geom::geography) END AS distance_m,
                   v.source_id, v.license_id, v.license_name, v.license_url, v.attribution_text,
                   v.data_date, v.data_date_kind,
                   potential.building_share_percent, type.category, age.age_class,
                   permission.permission_type,
                   solar.suitable_area_m2, solar.peak_power_kw, solar.monument,
                   solar.calculator_url, solar.note,
                   (SELECT array_agg(ARRAY[side.peak_power_kw, side.yield_kwh_per_kw, side.slope_degrees,
                                           side.direction_degrees] ORDER BY side.position)
                    FROM solar_roof_side side WHERE side.area_id = a.id) AS roof_sides,
                   ground.yield_class, ground.borehole_depth_metres, ground.operating_hours_per_year,
                   mix.heat_network_percent, mix.electric_percent, mix.biogenic_percent, mix.fossil_percent,
                   mix.unknown_percent
            FROM building_check_area a
            JOIN data_version v ON v.id = a.data_version_id AND v.status = 'ACTIVE'
            CROSS JOIN location l
            LEFT JOIN heat_pump_potential potential ON potential.area_id = a.id
            LEFT JOIN building_type type ON type.area_id = a.id
            LEFT JOIN building_age age ON age.area_id = a.id
            LEFT JOIN geothermal_permission permission ON permission.area_id = a.id
            LEFT JOIN solar_potential solar ON solar.area_id = a.id
            LEFT JOIN ground_source_yield ground ON ground.area_id = a.id
            LEFT JOIN heating_mix mix ON mix.area_id = a.id
            WHERE a.city = :city
              AND (ST_Intersects(a.geom, l.geom)
                   OR (ST_DWithin(a.geom, l.geom, :toleranceDegrees)
                       AND ST_DWithin(a.geom::geography, l.geom::geography, :toleranceMetres)))
            """;

    private final JdbcClient jdbcClient;

    public JdbcBuildingCheckCandidates(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public List<FactCandidate> within(LookupLocation location, City city, BoundaryTolerance tolerance) {
        return jdbcClient
                .sql(CANDIDATES)
                .param("wkb", location.wkb())
                .param("city", city.name())
                .param("toleranceMetres", tolerance.metres())
                .param("toleranceDegrees", tolerance.metres() / MIN_METRES_PER_DEGREE)
                .query((resultSet, rowNumber) -> toCandidate(resultSet))
                .list();
    }

    private static FactCandidate toCandidate(ResultSet row) throws SQLException {
        return new FactCandidate(
                toFact(row),
                row.getString("area_key"),
                row.getBoolean("contains_location"),
                row.getDouble("distance_m"),
                toSource(row));
    }

    private static BuildingCheckFact toFact(ResultSet row) throws SQLException {
        return switch (BuildingCheckKind.valueOf(row.getString("kind"))) {
            case HEAT_PUMP_GROUND_SOURCE -> new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, buildingShare(row));
            case HEAT_PUMP_AIR_SOURCE -> new HeatPumpPotential(HeatPumpType.AIR_SOURCE, buildingShare(row));
            case BUILDING_TYPE ->
                new BuildingType(Optional.ofNullable(row.getString("category")).map(BuildingTypeCategory::valueOf));
            case BUILDING_AGE ->
                new BuildingAge(Optional.ofNullable(row.getString("age_class")).map(BuildingAgeClass::valueOf));
            case GEOTHERMAL_PERMISSION ->
                new GeothermalPermission(
                        Optional.ofNullable(row.getString("permission_type")).map(GeothermalPermissionType::valueOf));
            case SOLAR_POTENTIAL ->
                new SolarPotential(
                        solarCapacity(row),
                        Optional.ofNullable(row.getObject("monument", Boolean.class)),
                        Optional.ofNullable(row.getString("calculator_url")).map(URI::create),
                        Optional.ofNullable(row.getString("note")).map(SolarNote::valueOf),
                        roofSides(row));
            case GROUND_SOURCE_YIELD ->
                new GroundSourceYield(
                        Optional.ofNullable(row.getString("yield_class")).map(GroundSourceYieldClass::valueOf),
                        row.getInt("borehole_depth_metres"),
                        row.getInt("operating_hours_per_year"));
            case HEATING_MIX -> new HeatingMix(heatingShares(row));
        };
    }

    private static OptionalInt buildingShare(ResultSet row) throws SQLException {
        int share = row.getInt("building_share_percent");
        return row.wasNull() ? OptionalInt.empty() : OptionalInt.of(share);
    }

    /** The area can be missing next to a power. */
    private static Optional<SolarCapacity> solarCapacity(ResultSet row) throws SQLException {
        double power = row.getDouble("peak_power_kw");
        return row.wasNull()
                ? Optional.empty()
                : Optional.of(
                        new SolarCapacity(power, Optional.ofNullable(row.getObject("suitable_area_m2", Double.class))));
    }

    /** The column is NULL if there are no sides; the direction of a flat side is null. */
    private static List<RoofSide> roofSides(ResultSet row) throws SQLException {
        Array sides = row.getArray("roof_sides");
        return sides == null
                ? List.of()
                : Arrays.stream((Double[][]) sides.getArray())
                        .map(side -> new RoofSide(side[0], side[1], side[2], Optional.ofNullable(side[3])))
                        .toList();
    }

    /** The five shares are either all present or all missing. */
    private static Optional<HeatingShares> heatingShares(ResultSet row) throws SQLException {
        int heatNetworkPercent = row.getInt("heat_network_percent");
        return row.wasNull()
                ? Optional.empty()
                : Optional.of(new HeatingShares(
                        heatNetworkPercent,
                        row.getInt("electric_percent"),
                        row.getInt("biogenic_percent"),
                        row.getInt("fossil_percent"),
                        row.getInt("unknown_percent")));
    }

    private static FactSource toSource(ResultSet row) throws SQLException {
        return new FactSource(
                row.getString("source_id"),
                new License(
                        row.getString("license_id"),
                        row.getString("license_name"),
                        URI.create(row.getString("license_url"))),
                Optional.ofNullable(row.getString("attribution_text")),
                new DataDate(
                        row.getObject("data_date", LocalDate.class),
                        DataDateKind.valueOf(row.getString("data_date_kind"))));
    }
}
