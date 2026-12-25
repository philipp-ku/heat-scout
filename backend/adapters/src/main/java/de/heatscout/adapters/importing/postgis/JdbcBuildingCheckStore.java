package de.heatscout.adapters.importing.postgis;

import de.heatscout.domain.shared.buildingcheck.BuildingAge;
import de.heatscout.domain.shared.buildingcheck.BuildingType;
import de.heatscout.domain.shared.buildingcheck.GeothermalPermission;
import de.heatscout.domain.shared.buildingcheck.GroundSourceYield;
import de.heatscout.domain.shared.buildingcheck.HeatPumpPotential;
import de.heatscout.usecases.importing.BuildingCheckStore;
import de.heatscout.usecases.importing.DataSetKey;
import de.heatscout.usecases.importing.DataVersionMetadata;
import de.heatscout.usecases.importing.DataVersionStore;
import de.heatscout.usecases.importing.ImportedBuildingCheckArea;
import de.heatscout.usecases.importing.SourceLock;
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
 * value in the detail table of its fact, where a missing value is NULL. Geometries are repaired and transformed to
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
        for (int i = 0; i < areas.size(); i++) {
            long areaId = areaIds.get(i);
            switch (areas.get(i).area().fact()) {
                case HeatPumpPotential potential ->
                    potentials.add(areaId, valueOrNull(potential.buildingSharePercent()));
                case BuildingType type -> buildingTypes.add(areaId, nameOrNull(type.category()));
                case BuildingAge age -> buildingAges.add(areaId, nameOrNull(age.ageClass()));
                case GeothermalPermission permission ->
                    geothermalPermissions.add(areaId, nameOrNull(permission.type()));
                case GroundSourceYield groundSourceYield -> throw new UnsupportedOperationException("STUB (#144)");
            }
        }
        potentials.insert();
        buildingTypes.insert();
        buildingAges.insert();
        geothermalPermissions.insert();
    }

    private static Integer valueOrNull(OptionalInt value) {
        return value.isPresent() ? value.getAsInt() : null;
    }

    private static String nameOrNull(Optional<? extends Enum<?>> value) {
        return value.map(Enum::name).orElse(null);
    }

    /** Collects the rows of one detail table, each with an area id and a value, and inserts them as one batch. */
    private final class DetailRows {

        private final JdbcClient.BatchSpec batch;
        private final int valueType;
        private boolean empty = true;

        DetailRows(String insertStatement, int valueType) {
            this.batch = jdbcClient.sql(insertStatement).batch();
            this.valueType = valueType;
        }

        void add(long areaId, Object valueOrNull) {
            batch.entry(entry -> entry.param(1, areaId, Types.BIGINT).param(2, valueOrNull, valueType));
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
