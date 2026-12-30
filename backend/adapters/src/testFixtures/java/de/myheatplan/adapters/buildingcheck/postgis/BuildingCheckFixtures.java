package de.myheatplan.adapters.buildingcheck.postgis;

import de.myheatplan.domain.buildingcheck.FactSource;
import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermission;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYield;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatingMix;
import de.myheatplan.domain.shared.buildingcheck.HeatingShares;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.domain.shared.heatsupply.City;
import java.net.URI;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

/**
 * Test support: writes data versions of the building check with their license, attribution and data date, and areas
 * with their fact, into the MyHeatPlan schema through plain JDBC. Geometries are given as WKT in the source CRS and
 * transformed to EPSG:4326, as the import does (ADR-0005). Points, WKT helpers, status changes and the clean-up come
 * from {@link de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures}. Not production code.
 */
public final class BuildingCheckFixtures {

    /** Data set of the Berlin building type and age. */
    public static final String BUILDINGS = "BUILDINGS";

    /** Data set of the Berlin geothermal permission. */
    public static final String GEOTHERMAL_PERMISSION = "GEOTHERMAL_PERMISSION";

    /** Data set of the Berlin ground-source yield. */
    public static final String GROUND_SOURCE_YIELD = "GROUND_SOURCE_YIELD";

    /** Data set of the Hamburg heating mix. */
    public static final String HEATING_MIX = "HEATING_MIX";

    /** Data set of the Hamburg heat pump potential. */
    public static final String HEAT_PUMP_POTENTIAL = "HEAT_PUMP_POTENTIAL";

    /** Data set of the solar potential of Berlin and Hamburg. */
    public static final String SOLAR_POTENTIAL = "SOLAR_POTENTIAL";

    /** Berlin source with a license that requires no attribution. */
    public static final FactSource BERLIN_SOURCE = new FactSource(
            "DS-BER-01",
            new License(
                    "dl-de/zero-2-0",
                    "Datenlizenz Deutschland – Zero – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/zero-2-0")),
            Optional.empty(),
            new DataDate(LocalDate.of(2026, 12, 23), DataDateKind.IMPORT_DATE));

    /** Berlin source with a license that requires no attribution, but with a voluntary one. */
    public static final FactSource BERLIN_GEOTHERMAL_SOURCE = new FactSource(
            "DS-BER-03",
            BERLIN_SOURCE.license(),
            Optional.of("Geoportal Berlin / Bohrtiefen der oberflächennahen Geothermie"
                    + " und Informationen zum wasserbehördlichen Vollzug"),
            new DataDate(LocalDate.of(2026, 12, 25), DataDateKind.IMPORT_DATE));

    /** Berlin source of the solar potential with a voluntary credit. */
    public static final FactSource BERLIN_SOLAR_SOURCE = new FactSource(
            "DS-BER-04",
            new License(
                    "dl-de/zero-2-0",
                    "Datenlizenz Deutschland – Zero – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/zero-2-0")),
            Optional.of("Geoportal Berlin / Solarpotenzial - Solarrechner (Umweltatlas)"),
            new DataDate(LocalDate.of(2026, 12, 25), DataDateKind.IMPORT_DATE));

    /** Hamburg source of the solar potential, whose license requires attribution. */
    public static final FactSource HAMBURG_SOLAR_SOURCE = new FactSource(
            "DS-HH-06",
            new License(
                    "dl-de/by-2-0",
                    "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/by-2-0")),
            Optional.of("Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)"),
            new DataDate(LocalDate.of(2026, 12, 26), DataDateKind.IMPORT_DATE));

    /** Berlin source of the ground-source yield, also with a voluntary attribution. */
    public static final FactSource BERLIN_YIELD_SOURCE = new FactSource(
            "DS-BER-05",
            BERLIN_SOURCE.license(),
            Optional.of("Geoportal Berlin / Geothermisches Potenzial (Umweltatlas)"),
            new DataDate(LocalDate.of(2026, 12, 25), DataDateKind.IMPORT_DATE));

    /** Hamburg source with a license that requires attribution. */
    public static final FactSource HAMBURG_SOURCE = new FactSource(
            "DS-HH-03",
            new License(
                    "dl-de/by-2-0",
                    "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/by-2-0")),
            Optional.of("Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft"),
            new DataDate(LocalDate.of(2026, 12, 24), DataDateKind.IMPORT_DATE));

    /** Hamburg source of the heating mix with a voluntary attribution. */
    public static final FactSource HAMBURG_HEATING_MIX_SOURCE = new FactSource(
            "DS-HH-01",
            BERLIN_SOURCE.license(),
            Optional.of("Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft"
                    + " / Aktuelle Wärmeversorgung - kommunale Wärmeplanung Hamburg"),
            new DataDate(LocalDate.of(2026, 12, 25), DataDateKind.IMPORT_DATE));

    private static final String INSERT_VERSION = """
            INSERT INTO data_version (source_id, data_set, status, activated_at, license_id, license_name, license_url,
                                      attribution_text, data_date, data_date_kind)
            VALUES (?, ?, ?, CASE WHEN ? = 'ACTIVE' THEN now() END, ?, ?, ?, ?, ?, ?)
            RETURNING id
            """;

    private static final String INSERT_AREA = """
            INSERT INTO building_check_area (data_version_id, city, area_key, kind, geom)
            VALUES (?, ?, ?, ?, ST_Multi(ST_Transform(ST_GeomFromText(?, ?), 4326)))
            RETURNING id
            """;

    private static final String INSERT_SOLAR_POTENTIAL = """
            INSERT INTO solar_potential (area_id, suitable_area_m2, peak_power_kw, monument, calculator_url, note)
            VALUES (?, ?, ?, ?, ?, ?)
            """;

    private static final String INSERT_ROOF_SIDE = """
            INSERT INTO solar_roof_side (area_id, position, peak_power_kw, yield_kwh_per_kw, slope_degrees,
                                         direction_degrees)
            VALUES (?, ?, ?, ?, ?, ?)
            """;

    private static final String INSERT_YIELD = """
            INSERT INTO ground_source_yield (area_id, yield_class, borehole_depth_metres, operating_hours_per_year)
            VALUES (?, ?, ?, ?)
            """;

    private static final String INSERT_HEATING_MIX = """
            INSERT INTO heating_mix (area_id, heat_network_percent, electric_percent, biogenic_percent, fossil_percent,
                                     unknown_percent)
            VALUES (?, ?, ?, ?, ?, ?)
            """;

    private final DataSource dataSource;

    public BuildingCheckFixtures(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Inserts a data version with the metadata of the source and status {@code IMPORTING}, {@code ACTIVE}, … */
    public long insertVersion(FactSource source, String dataSet, String status) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(INSERT_VERSION)) {
            statement.setString(1, source.sourceId());
            statement.setString(2, dataSet);
            statement.setString(3, status);
            statement.setString(4, status);
            statement.setString(5, source.license().id());
            statement.setString(6, source.license().name());
            statement.setString(7, source.license().url().toString());
            statement.setString(8, source.attributionText().orElse(null));
            statement.setObject(9, source.dataDate().date());
            statement.setString(10, source.dataDate().kind().name());
            return singleLong(statement);
        } catch (SQLException e) {
            throw new IllegalStateException("could not insert a data version of " + source.sourceId(), e);
        }
    }

    /**
     * Inserts an area with its fact into the given version; a missing value of the fact is stored as NULL.
     *
     * @param wkt polygon or multipolygon in the CRS {@code srid}
     */
    public long insertArea(long versionId, City city, String areaKey, BuildingCheckFact fact, String wkt, int srid) {
        try (Connection connection = dataSource.getConnection()) {
            long areaId = insertAreaRow(connection, versionId, city, areaKey, fact, wkt, srid);
            insertFact(connection, areaId, fact);
            return areaId;
        } catch (SQLException e) {
            throw new IllegalStateException("could not insert area " + areaKey, e);
        }
    }

    private static long insertAreaRow(
            Connection connection,
            long versionId,
            City city,
            String areaKey,
            BuildingCheckFact fact,
            String wkt,
            int srid)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_AREA)) {
            statement.setLong(1, versionId);
            statement.setString(2, city.name());
            statement.setString(3, areaKey);
            statement.setString(4, fact.kind().name());
            statement.setString(5, wkt);
            statement.setInt(6, srid);
            return singleLong(statement);
        }
    }

    private static void insertFact(Connection connection, long areaId, BuildingCheckFact fact) throws SQLException {
        switch (fact) {
            case HeatPumpPotential potential ->
                insertValue(
                        connection,
                        "INSERT INTO heat_pump_potential (area_id, building_share_percent) VALUES (?, ?)",
                        areaId,
                        potential.buildingSharePercent().isPresent()
                                ? potential.buildingSharePercent().getAsInt()
                                : null,
                        Types.SMALLINT);
            case BuildingType type ->
                insertValue(
                        connection,
                        "INSERT INTO building_type (area_id, category) VALUES (?, ?)",
                        areaId,
                        type.category().map(Enum::name).orElse(null),
                        Types.VARCHAR);
            case BuildingAge age ->
                insertValue(
                        connection,
                        "INSERT INTO building_age (area_id, age_class) VALUES (?, ?)",
                        areaId,
                        age.ageClass().map(Enum::name).orElse(null),
                        Types.VARCHAR);
            case GeothermalPermission permission ->
                insertValue(
                        connection,
                        "INSERT INTO geothermal_permission (area_id, permission_type) VALUES (?, ?)",
                        areaId,
                        permission.type().map(Enum::name).orElse(null),
                        Types.VARCHAR);
            case SolarPotential solar -> {
                insertSolarPotential(connection, areaId, solar);
                insertRoofSides(connection, areaId, solar.roofSides());
            }
            case GroundSourceYield groundSourceYield -> insertYield(connection, areaId, groundSourceYield);
            case HeatingMix heatingMix -> insertHeatingMix(connection, areaId, heatingMix);
        }
    }

    private static void insertYield(Connection connection, long areaId, GroundSourceYield groundSourceYield)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_YIELD)) {
            statement.setLong(1, areaId);
            statement.setString(
                    2, groundSourceYield.yieldClass().map(Enum::name).orElse(null));
            statement.setInt(3, groundSourceYield.boreholeDepthMetres());
            statement.setInt(4, groundSourceYield.operatingHoursPerYear());
            statement.executeUpdate();
        }
    }

    private static void insertHeatingMix(Connection connection, long areaId, HeatingMix heatingMix)
            throws SQLException {
        Optional<HeatingShares> shares = heatingMix.shares();
        try (PreparedStatement statement = connection.prepareStatement(INSERT_HEATING_MIX)) {
            statement.setLong(1, areaId);
            statement.setObject(2, shares.map(HeatingShares::heatNetworkPercent).orElse(null), Types.SMALLINT);
            statement.setObject(3, shares.map(HeatingShares::electricPercent).orElse(null), Types.SMALLINT);
            statement.setObject(4, shares.map(HeatingShares::biogenicPercent).orElse(null), Types.SMALLINT);
            statement.setObject(5, shares.map(HeatingShares::fossilPercent).orElse(null), Types.SMALLINT);
            statement.setObject(6, shares.map(HeatingShares::unknownPercent).orElse(null), Types.SMALLINT);
            statement.executeUpdate();
        }
    }

    private static void insertValue(Connection connection, String sql, long areaId, Object valueOrNull, int sqlType)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, areaId);
            statement.setObject(2, valueOrNull, sqlType);
            statement.executeUpdate();
        }
    }

    private static void insertSolarPotential(Connection connection, long areaId, SolarPotential solar)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_SOLAR_POTENTIAL)) {
            statement.setLong(1, areaId);
            statement.setObject(
                    2,
                    solar.capacity()
                            .flatMap(SolarCapacity::suitableAreaSquareMetres)
                            .orElse(null),
                    Types.DOUBLE);
            statement.setObject(
                    3, solar.capacity().map(SolarCapacity::peakPowerKilowatts).orElse(null), Types.DOUBLE);
            statement.setObject(4, solar.monument().orElse(null), Types.BOOLEAN);
            statement.setString(5, solar.calculatorUrl().map(URI::toString).orElse(null));
            statement.setString(6, solar.note().map(Enum::name).orElse(null));
            statement.executeUpdate();
        }
    }

    /** Inserts the last side first, so that a lookup cannot rely on the order of the rows. */
    private static void insertRoofSides(Connection connection, long areaId, List<RoofSide> sides) throws SQLException {
        for (int position = sides.size() - 1; position >= 0; position--) {
            RoofSide side = sides.get(position);
            try (PreparedStatement statement = connection.prepareStatement(INSERT_ROOF_SIDE)) {
                statement.setLong(1, areaId);
                statement.setInt(2, position);
                statement.setDouble(3, side.peakPowerKilowatts());
                statement.setDouble(4, side.yieldKilowattHoursPerKilowatt());
                statement.setDouble(5, side.slopeDegrees());
                statement.setObject(6, side.directionDegrees().orElse(null), Types.DOUBLE);
                statement.executeUpdate();
            }
        }
    }

    private static long singleLong(PreparedStatement statement) throws SQLException {
        try (ResultSet row = statement.executeQuery()) {
            row.next();
            return row.getLong(1);
        }
    }
}
