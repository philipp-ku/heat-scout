package de.myheatplan.adapters.importing.postgis;

import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import de.myheatplan.usecases.importing.DataSetKey;
import de.myheatplan.usecases.importing.DataVersionMetadata;
import de.myheatplan.usecases.importing.DataVersionStore;
import de.myheatplan.usecases.importing.HeatSupplyAreaStore;
import de.myheatplan.usecases.importing.ImportedArea;
import de.myheatplan.usecases.importing.SourceLock;
import java.sql.Types;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stores imported heat supply areas in PostGIS through JDBC; invalid geometries are repaired with {@code
 * ST_MakeValid} in the source CRS, then all geometries are transformed to EPSG:4326 with {@code ST_Transform}
 * (ADR-0005) and repaired again if the transformation made them invalid, versions are switched after success and old
 * versions deleted afterwards (ADR-0008, #58), and the areas of the active version are counted for the plausibility
 * check (#59). Import runs of the same data set are kept apart by a PostgreSQL session advisory lock per data set.
 * Locks and data versions are delegated to {@link JdbcDataVersions}; areas and statements of deleted versions go with
 * them through {@code ON DELETE CASCADE}.
 */
public final class JdbcHeatSupplyAreaStore implements HeatSupplyAreaStore {

    private static final String ID_COLUMN = "id";

    /**
     * Last column and FROM clause of the SELECT that inserts an area, shared by the area stores; its parameters are
     * the WKB and the SRID. Repairs an invalid geometry and keeps only its polygons; valid geometries stay unchanged.
     * The check is repeated after the transformation, because it can make the ring of a very narrow polygon cross
     * itself (area 713 of DS-BER-05). {@code OFFSET 0} keeps PostgreSQL from merging the subqueries, which would
     * transform and check each geometry several times.
     */
    static final String REPAIRED_WGS84_GEOMETRY_FROM_WKB = """
            ST_Multi(CASE WHEN ST_IsValid(t) THEN t ELSE ST_CollectionExtract(ST_MakeValid(t), 3) END)
            FROM (SELECT ST_Transform(
                      CASE WHEN ST_IsValid(g) THEN g ELSE ST_CollectionExtract(ST_MakeValid(g), 3) END, 4326) AS t
                  FROM (SELECT ST_GeomFromWKB(?, ?) AS g OFFSET 0) AS source_geometry
                  OFFSET 0) AS transformed_geometry
            """;

    private static final String INSERT_AREA = """
            INSERT INTO heat_supply_area (data_version_id, city, area_key, geom)
            SELECT ?, ?, ?, """ + " " + REPAIRED_WGS84_GEOMETRY_FROM_WKB;

    private static final String INSERT_STATEMENT = """
            INSERT INTO supply_statement (area_id, kind, reference_year, category, qualifier,
                                          expected_from, expected_until, network_kind)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    /** Has no row if the data set has no active version. */
    private static final String COUNT_ACTIVE_AREAS = """
            SELECT count(a.id)::int
            FROM data_version v LEFT JOIN heat_supply_area a ON a.data_version_id = v.id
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
    public JdbcHeatSupplyAreaStore(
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
    public void storeAreas(long versionId, List<ImportedArea> areas) {
        if (areas.isEmpty()) {
            return;
        }
        transactionTemplate.executeWithoutResult(status -> {
            List<Long> areaIds = insertAreas(versionId, areas);
            insertStatements(areas, areaIds);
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

    private List<Long> insertAreas(long versionId, List<ImportedArea> areas) {
        JdbcClient.BatchSpec batch = jdbcClient.sql(INSERT_AREA).batch();
        for (ImportedArea imported : areas) {
            batch.entry(entry -> entry.param(versionId)
                    .param(imported.area().city().name())
                    .param(imported.area().sourceRef().areaKey())
                    .param(imported.geometry().wkb())
                    .param(imported.geometry().srid()));
        }
        return insertAndReturnIds(batch);
    }

    /**
     * Executes the batch and returns the generated ids in batch order, as the PostgreSQL driver returns them; the
     * area stores rely on it to insert the details of each area.
     */
    static List<Long> insertAndReturnIds(JdbcClient.BatchSpec batch) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        batch.update(keyHolder, ID_COLUMN);
        return keyHolder.getKeyList().stream()
                .map(JdbcHeatSupplyAreaStore::idOf)
                .toList();
    }

    private void insertStatements(List<ImportedArea> areas, List<Long> areaIds) {
        JdbcClient.BatchSpec batch = jdbcClient.sql(INSERT_STATEMENT).batch();
        for (int i = 0; i < areas.size(); i++) {
            long areaId = areaIds.get(i);
            for (SupplyStatement statement : areas.get(i).area().outlook()) {
                batch.entry(entry -> entry.param(1, areaId, Types.BIGINT)
                        .param(2, statement.kind().name(), Types.VARCHAR)
                        .param(3, statement.referenceYear().getValue(), Types.SMALLINT)
                        .param(4, statement.category().name(), Types.VARCHAR)
                        .param(5, nameOrNull(statement.qualifier()), Types.VARCHAR)
                        .param(6, yearOrNull(statement.expectedPeriod().flatMap(ExpectedPeriod::from)), Types.SMALLINT)
                        .param(7, yearOrNull(statement.expectedPeriod().flatMap(ExpectedPeriod::until)), Types.SMALLINT)
                        .param(8, nameOrNull(statement.networkKind()), Types.VARCHAR));
            }
        }
        batch.update();
    }

    private static long idOf(Map<String, Object> keys) {
        return ((Number) keys.get(ID_COLUMN)).longValue();
    }

    private static String nameOrNull(Optional<? extends Enum<?>> value) {
        return value.map(Enum::name).orElse(null);
    }

    private static Integer yearOrNull(Optional<Year> year) {
        return year.map(Year::getValue).orElse(null);
    }
}
