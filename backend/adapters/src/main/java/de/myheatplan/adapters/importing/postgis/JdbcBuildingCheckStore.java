package de.myheatplan.adapters.importing.postgis;

import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermission;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYield;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatingMix;
import de.myheatplan.domain.shared.buildingcheck.HeatingShares;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.usecases.importing.BuildingCheckStore;
import de.myheatplan.usecases.importing.DataSetKey;
import de.myheatplan.usecases.importing.DataVersionMetadata;
import de.myheatplan.usecases.importing.DataVersionStore;
import de.myheatplan.usecases.importing.ImportedBuildingCheckArea;
import de.myheatplan.usecases.importing.SourceLock;
import java.net.URI;
import java.sql.Types;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stores imported building check areas in PostGIS through JDBC (ADR-0015): one row per area and one row with its
 * values in the detail table of its fact, where a missing value is NULL. The roof sides of a solar potential have a
 * table of their own with one row per side (ADR-0017). Geometries are repaired and transformed to
 * EPSG:4326 like those of {@link JdbcHeatSupplyAreaStore} (ADR-0005). Locks and data versions are delegated to
 * {@link JdbcDataVersions}; areas and values of deleted versions go with them through {@code ON DELETE CASCADE}.
 */
public final class JdbcBuildingCheckStore implements BuildingCheckStore {

    private static final String INSERT_AREA = """
            INSERT INTO building_check_area (data_version_id, city, area_key, kind, geom)
            SELECT ?, ?, ?, ?, """ + " " + JdbcHeatSupplyAreaStore.REPAIRED_WGS84_GEOMETRY_FROM_WKB;

    private static final String INSERT_HEAT_PUMP_POTENTIAL =
            "INSERT INTO heat_pump_potential (area_id, building_share_percent) VALUES (?, ?)";

    private static final String INSERT_BUILDING_TYPE = "INSERT INTO building_type (area_id, category) VALUES (?, ?)";

    private static final String INSERT_BUILDING_AGE = "INSERT INTO building_age (area_id, age_class) VALUES (?, ?)";

    private static final String INSERT_GEOTHERMAL_PERMISSION =
            "INSERT INTO geothermal_permission (area_id, permission_type) VALUES (?, ?)";

    private static final String INSERT_SOLAR_POTENTIAL = """
            INSERT INTO solar_potential
                (area_id, suitable_area_m2, peak_power_kw, monument, calculator_url, note)
            VALUES (?, ?, ?, ?, ?, ?)
            """;

    private static final String INSERT_ROOF_SIDE = """
            INSERT INTO solar_roof_side
                (area_id, position, peak_power_kw, yield_kwh_per_kw, slope_degrees, direction_degrees)
            VALUES (?, ?, ?, ?, ?, ?)
            """;

    private static final String INSERT_GROUND_SOURCE_YIELD = """
            INSERT INTO ground_source_yield (area_id, yield_class, borehole_depth_metres, operating_hours_per_year)
            VALUES (?, ?, ?, ?)
            """;

    private static final String INSERT_HEATING_MIX = """
            INSERT INTO heating_mix
                (area_id, heat_network_percent, electric_percent, biogenic_percent, fossil_percent, unknown_percent)
            VALUES (?, ?, ?, ?, ?, ?)
            """;

    /** Has no row if the data set has no active version. */
    private static final String COUNT_ACTIVE_AREAS = """
            SELECT count(a.id)::int
            FROM data_version v LEFT JOIN building_check_area a ON a.data_version_id = v.id
            WHERE v.source_id = ? AND v.data_set = ? AND v.status = 'ACTIVE'
            GROUP BY v.id
            """;

    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;
    private final DataVersionStore dataVersions;

    /**
     * Creates the store.
     *
     * @param jdbcClient client for the data versions and areas
     * @param transactionTemplate transactions for storing and activating
     * @param dataSource source of the dedicated connections that hold the locks of the data sets
     */
    public JdbcBuildingCheckStore(
            JdbcClient jdbcClient, TransactionTemplate transactionTemplate, DataSource dataSource) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient, "jdbcClient must not be null");
        this.transactionTemplate = Objects.requireNonNull(transactionTemplate, "transactionTemplate must not be null");
        this.dataVersions = new JdbcDataVersions(jdbcClient, transactionTemplate, dataSource);
    }

    @Override
    public Optional<SourceLock> tryLock(DataSetKey dataSetKey) {
        return dataVersions.tryLock(dataSetKey);
    }

    @Override
    public OptionalInt countActiveAreas(DataSetKey dataSetKey) {
        return jdbcClient
                .sql(COUNT_ACTIVE_AREAS)
                .param(dataSetKey.sourceId())
                .param(dataSetKey.dataSet().name())
                .query(Integer.class)
                .optional()
                .map(OptionalInt::of)
                .orElseGet(OptionalInt::empty);
    }

    @Override
    public long beginVersion(DataVersionMetadata metadata) {
        return dataVersions.beginVersion(metadata);
    }

    @Override
    public void storeAreas(long versionId, List<ImportedBuildingCheckArea> areas) {
        if (areas.isEmpty()) {
            return;
        }
        transactionTemplate.executeWithoutResult(status -> {
            List<Long> areaIds = insertAreas(versionId, areas);
            insertFacts(areas, areaIds);
        });
    }

    @Override
    public void activate(long versionId) {
        dataVersions.activate(versionId);
    }

    @Override
    public void markFailed(long versionId) {
        dataVersions.markFailed(versionId);
    }

    @Override
    public int deleteOldVersions(DataSetKey dataSetKey) {
        return dataVersions.deleteOldVersions(dataSetKey);
    }

    private List<Long> insertAreas(long versionId, List<ImportedBuildingCheckArea> areas) {
        JdbcClient.BatchSpec batch = jdbcClient.sql(INSERT_AREA).batch();
        for (ImportedBuildingCheckArea imported : areas) {
            batch.entry(entry -> entry.param(versionId)
                    .param(imported.area().city().name())
                    .param(imported.area().sourceRef().areaKey())
                    .param(imported.area().fact().kind().name())
                    .param(imported.geometry().wkb())
                    .param(imported.geometry().srid()));
        }
        return JdbcHeatSupplyAreaStore.insertAndReturnIds(batch);
    }

    private void insertFacts(List<ImportedBuildingCheckArea> areas, List<Long> areaIds) {
        DetailRows potentials = new DetailRows(INSERT_HEAT_PUMP_POTENTIAL, Types.SMALLINT);
        DetailRows buildingTypes = new DetailRows(INSERT_BUILDING_TYPE, Types.VARCHAR);
        DetailRows buildingAges = new DetailRows(INSERT_BUILDING_AGE, Types.VARCHAR);
        DetailRows geothermalPermissions = new DetailRows(INSERT_GEOTHERMAL_PERMISSION, Types.VARCHAR);
        DetailRows solarPotentials = new DetailRows(
                INSERT_SOLAR_POTENTIAL, Types.DOUBLE, Types.DOUBLE, Types.BOOLEAN, Types.VARCHAR, Types.VARCHAR);
        DetailRows roofSides = new DetailRows(
                INSERT_ROOF_SIDE, Types.SMALLINT, Types.DOUBLE, Types.DOUBLE, Types.DOUBLE, Types.DOUBLE);
        DetailRows groundSourceYields =
                new DetailRows(INSERT_GROUND_SOURCE_YIELD, Types.VARCHAR, Types.INTEGER, Types.INTEGER);
        DetailRows heatingMixes = new DetailRows(
                INSERT_HEATING_MIX, Types.SMALLINT, Types.SMALLINT, Types.SMALLINT, Types.SMALLINT, Types.SMALLINT);
        for (int i = 0; i < areas.size(); i++) {
            long areaId = areaIds.get(i);
            switch (areas.get(i).area().fact()) {
                case HeatPumpPotential potential ->
                    potentials.add(areaId, valueOrNull(potential.buildingSharePercent()));
                case BuildingType type -> buildingTypes.add(areaId, nameOrNull(type.category()));
                case BuildingAge age -> buildingAges.add(areaId, nameOrNull(age.ageClass()));
                case GeothermalPermission permission ->
                    geothermalPermissions.add(areaId, nameOrNull(permission.type()));
                case SolarPotential solar -> {
                    addSolarPotential(solarPotentials, areaId, solar);
                    addRoofSides(roofSides, areaId, solar.roofSides());
                }
                case GroundSourceYield groundSourceYield ->
                    groundSourceYields.add(
                            areaId,
                            nameOrNull(groundSourceYield.yieldClass()),
                            groundSourceYield.boreholeDepthMetres(),
                            groundSourceYield.operatingHoursPerYear());
                case HeatingMix heatingMix -> addHeatingMix(heatingMixes, areaId, heatingMix);
            }
        }
        potentials.insert();
        buildingTypes.insert();
        buildingAges.insert();
        geothermalPermissions.insert();
        solarPotentials.insert();
        roofSides.insert();
        groundSourceYields.insert();
        heatingMixes.insert();
    }

    private static void addSolarPotential(DetailRows rows, long areaId, SolarPotential solar) {
        rows.add(
                areaId,
                solar.capacity()
                        .flatMap(SolarCapacity::suitableAreaSquareMetres)
                        .orElse(null),
                solar.capacity().map(SolarCapacity::peakPowerKilowatts).orElse(null),
                solar.monument().orElse(null),
                solar.calculatorUrl().map(URI::toString).orElse(null),
                nameOrNull(solar.note()));
    }

    /** The position keeps the order of the sides. */
    private static void addRoofSides(DetailRows rows, long areaId, List<RoofSide> sides) {
        for (int position = 0; position < sides.size(); position++) {
            RoofSide side = sides.get(position);
            rows.add(
                    areaId,
                    position,
                    side.peakPowerKilowatts(),
                    side.yieldKilowattHoursPerKilowatt(),
                    side.slopeDegrees(),
                    side.directionDegrees().orElse(null));
        }
    }

    private static void addHeatingMix(DetailRows rows, long areaId, HeatingMix heatingMix) {
        Optional<HeatingShares> shares = heatingMix.shares();
        rows.add(
                areaId,
                shares.map(HeatingShares::heatNetworkPercent).orElse(null),
                shares.map(HeatingShares::electricPercent).orElse(null),
                shares.map(HeatingShares::biogenicPercent).orElse(null),
                shares.map(HeatingShares::fossilPercent).orElse(null),
                shares.map(HeatingShares::unknownPercent).orElse(null));
    }

    private static Integer valueOrNull(OptionalInt value) {
        return value.isPresent() ? value.getAsInt() : null;
    }

    private static String nameOrNull(Optional<? extends Enum<?>> value) {
        return value.map(Enum::name).orElse(null);
    }

    /** Collects the rows of one detail table, each with an area id and its values, and inserts them as one batch. */
    private final class DetailRows {

        private final JdbcClient.BatchSpec batch;
        private final int[] valueTypes;
        private boolean empty = true;

        DetailRows(String insertStatement, int... valueTypes) {
            this.batch = jdbcClient.sql(insertStatement).batch();
            this.valueTypes = valueTypes;
        }

        /** Adds a row; the values are in the order of the value types, and a missing one is null. */
        void add(long areaId, Object... valuesOrNull) {
            batch.entry(entry -> {
                entry.param(1, areaId, Types.BIGINT);
                for (int i = 0; i < valueTypes.length; i++) {
                    entry.param(i + 2, valuesOrNull[i], valueTypes[i]);
                }
            });
            empty = false;
        }

        /** Does nothing without rows, because an import has only the facts of its source. */
        void insert() {
            if (!empty) {
                batch.update();
            }
        }
    }
}
