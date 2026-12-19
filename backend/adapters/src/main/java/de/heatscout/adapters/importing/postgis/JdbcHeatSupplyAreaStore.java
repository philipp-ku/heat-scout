package de.heatscout.adapters.importing.postgis;

import de.heatscout.domain.shared.heatsupply.ExpectedPeriod;
import de.heatscout.domain.shared.heatsupply.SupplyStatement;
import de.heatscout.usecases.importing.DataVersionMetadata;
import de.heatscout.usecases.importing.HeatSupplyAreaStore;
import de.heatscout.usecases.importing.ImportedArea;
import de.heatscout.usecases.importing.License;
import de.heatscout.usecases.importing.SourceDescription;
import de.heatscout.usecases.importing.SourceLock;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import javax.sql.DataSource;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stores imported heat supply areas in PostGIS through JDBC; invalid geometries are repaired with {@code
 * ST_MakeValid} in the source CRS, then all geometries are transformed to EPSG:4326 with {@code
 * ST_Transform} (ADR-0005), versions are switched after success and old versions deleted afterwards
 * (ADR-0008, #58), and the areas of the active version are counted for the plausibility check (#59). Import
 * runs of the same
 * source are kept apart by a PostgreSQL session advisory lock per source.
 */
public final class JdbcHeatSupplyAreaStore implements HeatSupplyAreaStore {

    private static final String ID_COLUMN = "id";

    private static final String INSERT_VERSION = """
            INSERT INTO data_version (source_id, status, license_id, license_name, license_url,
                                      attribution_text, data_date, data_date_kind)
            VALUES (?, 'IMPORTING', ?, ?, ?, ?, ?, ?)
            """;

    /** Repairs an invalid geometry and keeps only its polygons; valid geometries stay unchanged. */
    private static final String INSERT_AREA = """
            INSERT INTO heat_supply_area (data_version_id, city, area_key, geom)
            SELECT ?, ?, ?, ST_Multi(ST_Transform(
                CASE WHEN ST_IsValid(g) THEN g ELSE ST_CollectionExtract(ST_MakeValid(g), 3) END, 4326))
            FROM (SELECT ST_GeomFromWKB(?, ?) AS g) AS source_geometry
            """;

    private static final String INSERT_STATEMENT = """
            INSERT INTO supply_statement (area_id, kind, reference_year, category, qualifier,
                                          expected_from, expected_until, network_kind)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;

    /** Has no row if the source has no active version. */
    private static final String COUNT_ACTIVE_AREAS = """
            SELECT count(a.id)::int
            FROM data_version v LEFT JOIN heat_supply_area a ON a.data_version_id = v.id
            WHERE v.source_id = ? AND v.status = 'ACTIVE'
            GROUP BY v.id
            """;

    private static final String SUPERSEDE_ACTIVE_VERSION = """
            UPDATE data_version SET status = 'SUPERSEDED'
            WHERE status = 'ACTIVE' AND source_id = (SELECT source_id FROM data_version WHERE id = ?)
            """;

    private static final String ACTIVATE_VERSION = """
            UPDATE data_version SET status = 'ACTIVE', activated_at = now()
            WHERE id = ? AND status = 'IMPORTING'
            """;

    private static final String MARK_VERSION_FAILED = "UPDATE data_version SET status = 'FAILED' WHERE id = ?";

    /** Areas and statements of the deleted versions go with them through {@code ON DELETE CASCADE}. */
    private static final String DELETE_OLD_VERSIONS = """
            DELETE FROM data_version old
            WHERE old.source_id = ?
              AND (old.status = 'IMPORTING'
                   OR (old.status IN ('SUPERSEDED', 'FAILED')
                       AND old.id < (SELECT max(newest.id) FROM data_version newest
                                     WHERE newest.source_id = old.source_id AND newest.status = old.status)))
            """;

    private static final Log LOG = LogFactory.getLog(JdbcHeatSupplyAreaStore.class);

    /**
     * Class id of the import locks in the two-int key space of PostgreSQL advisory locks. The second key is
     * {@code hashtext(sourceId)}, a 32-bit hash: two sources whose ids collide would only block each other's
     * parallel runs, never corrupt data.
     */
    private static final int IMPORT_LOCK_CLASS_ID = 1;

    private static final String TRY_LOCK_SOURCE = "SELECT pg_try_advisory_lock(?, hashtext(?))";

    private static final String UNLOCK_SOURCE = "SELECT pg_advisory_unlock(?, hashtext(?))";

    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;
    private final DataSource dataSource;

    /**
     * Creates the store.
     *
     * @param jdbcClient client for the data versions and areas
     * @param transactionTemplate transactions for storing and activating
     * @param dataSource source of the dedicated connections that hold the source locks
     */
    public JdbcHeatSupplyAreaStore(
            JdbcClient jdbcClient, TransactionTemplate transactionTemplate, DataSource dataSource) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient, "jdbcClient must not be null");
        this.transactionTemplate = Objects.requireNonNull(transactionTemplate, "transactionTemplate must not be null");
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource must not be null");
    }

    /**
     * Takes a session advisory lock on a dedicated connection, which holds it until the lock is closed; if
     * the process dies, PostgreSQL releases it with the session.
     */
    @Override
    public Optional<SourceLock> tryLock(String sourceId) {
        Connection connection = DataSourceUtils.getConnection(dataSource);
        JdbcClient lockClient = JdbcClient.create(new SingleConnectionDataSource(connection, true));
        boolean locked = false;
        try {
            locked = advisoryLock(lockClient, TRY_LOCK_SOURCE, sourceId);
        } finally {
            if (!locked) {
                DataSourceUtils.releaseConnection(connection, dataSource);
            }
        }
        return locked ? Optional.of(() -> unlock(lockClient, connection, sourceId)) : Optional.empty();
    }

    @Override
    public OptionalInt countActiveAreas(String sourceId) {
        return jdbcClient
                .sql(COUNT_ACTIVE_AREAS)
                .param(sourceId)
                .query(Integer.class)
                .optional()
                .map(OptionalInt::of)
                .orElseGet(OptionalInt::empty);
    }

    @Override
    public long beginVersion(DataVersionMetadata metadata) {
        SourceDescription source = metadata.source();
        License license = source.license();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient
                .sql(INSERT_VERSION)
                .param(1, source.sourceId(), Types.VARCHAR)
                .param(2, license.id(), Types.VARCHAR)
                .param(3, license.name(), Types.VARCHAR)
                .param(4, license.url().toString(), Types.VARCHAR)
                .param(5, source.attributionText().orElse(null), Types.VARCHAR)
                .param(6, metadata.dataDate().date(), Types.DATE)
                .param(7, metadata.dataDate().kind().name(), Types.VARCHAR)
                .update(keyHolder, ID_COLUMN);
        return Objects.requireNonNull(keyHolder.getKeyAs(Long.class), "no id generated for data version");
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
        transactionTemplate.executeWithoutResult(status -> {
            jdbcClient.sql(SUPERSEDE_ACTIVE_VERSION).param(versionId).update();
            int activated = jdbcClient.sql(ACTIVATE_VERSION).param(versionId).update();
            if (activated == 0) {
                throw new IllegalStateException("data version " + versionId + " is not in status IMPORTING");
            }
        });
    }

    @Override
    public void markFailed(long versionId) {
        jdbcClient.sql(MARK_VERSION_FAILED).param(versionId).update();
    }

    /** Deletes in one statement and thus in one transaction. */
    @Override
    public int deleteOldVersions(String sourceId) {
        return jdbcClient.sql(DELETE_OLD_VERSIONS).param(sourceId).update();
    }

    /**
     * Releases the lock and hands the connection back. Releasing never fails the import: if the unlock does
     * not succeed, the connection is aborted, so PostgreSQL ends its session and with it the lock, and a
     * pool never gets a connection that still holds the lock (#51 review).
     */
    private void unlock(JdbcClient lockClient, Connection connection, String sourceId) {
        boolean unlocked = false;
        try {
            unlocked = advisoryLock(lockClient, UNLOCK_SOURCE, sourceId);
        } catch (RuntimeException e) {
            LOG.warn("Releasing the import lock of source " + sourceId + " failed; aborting its connection", e);
        }
        if (unlocked) {
            DataSourceUtils.releaseConnection(connection, dataSource);
        } else {
            abort(connection, sourceId);
        }
    }

    private static void abort(Connection connection, String sourceId) {
        try {
            connection.abort(Runnable::run);
        } catch (SQLException e) {
            LOG.warn("Aborting the lock connection of source " + sourceId + " failed", e);
        }
    }

    private static boolean advisoryLock(JdbcClient lockClient, String sql, String sourceId) {
        return lockClient
                .sql(sql)
                .param(IMPORT_LOCK_CLASS_ID)
                .param(sourceId)
                .query(Boolean.class)
                .single();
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
        KeyHolder keyHolder = new GeneratedKeyHolder();
        batch.update(keyHolder, ID_COLUMN);
        // The PostgreSQL driver returns the generated keys in batch order; insertStatements relies on it.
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
