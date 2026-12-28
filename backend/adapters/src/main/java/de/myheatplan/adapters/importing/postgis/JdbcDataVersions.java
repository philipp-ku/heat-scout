package de.myheatplan.adapters.importing.postgis;

import de.myheatplan.domain.shared.License;
import de.myheatplan.usecases.importing.DataSetKey;
import de.myheatplan.usecases.importing.DataVersionMetadata;
import de.myheatplan.usecases.importing.DataVersionStore;
import de.myheatplan.usecases.importing.SourceDescription;
import de.myheatplan.usecases.importing.SourceLock;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Objects;
import java.util.Optional;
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
 * Data version operations shared by the PostGIS stores through JDBC: versions are begun with the metadata of their
 * data set, switched after success and old versions deleted afterwards (ADR-0008, #58); the content of deleted
 * versions goes with them through {@code ON DELETE CASCADE}. Import runs of the same data set of a source are kept
 * apart by a PostgreSQL session advisory lock per data set (#51, ADR-0015). Touches only the table {@code
 * data_version}, so it is independent of the content of a version.
 */
final class JdbcDataVersions implements DataVersionStore {

    private static final String ID_COLUMN = "id";

    private static final String INSERT_VERSION = """
            INSERT INTO data_version (source_id, data_set, status, license_id, license_name, license_url,
                                      attribution_text, data_date, data_date_kind)
            VALUES (?, ?, 'IMPORTING', ?, ?, ?, ?, ?, ?)
            """;

    private static final String SUPERSEDE_ACTIVE_VERSION = """
            UPDATE data_version SET status = 'SUPERSEDED'
            WHERE status = 'ACTIVE'
              AND (source_id, data_set) = (SELECT source_id, data_set FROM data_version WHERE id = ?)
            """;

    private static final String ACTIVATE_VERSION = """
            UPDATE data_version SET status = 'ACTIVE', activated_at = now()
            WHERE id = ? AND status = 'IMPORTING'
            """;

    private static final String MARK_VERSION_FAILED = "UPDATE data_version SET status = 'FAILED' WHERE id = ?";

    /** The content of the deleted versions goes with them through {@code ON DELETE CASCADE}. */
    private static final String DELETE_OLD_VERSIONS = """
            DELETE FROM data_version old
            WHERE old.source_id = ? AND old.data_set = ?
              AND (old.status = 'IMPORTING'
                   OR (old.status IN ('SUPERSEDED', 'FAILED')
                       AND old.id < (SELECT max(newest.id) FROM data_version newest
                                     WHERE newest.source_id = old.source_id AND newest.data_set = old.data_set
                                       AND newest.status = old.status)))
            """;

    private static final Log LOG = LogFactory.getLog(JdbcDataVersions.class);

    /**
     * Class id of the import locks in the two-int key space of PostgreSQL advisory locks. The second key is {@code
     * hashtext} of source id and data set, a 32-bit hash: two data sets whose hashes collide would only block each
     * other's parallel runs, never corrupt data.
     */
    private static final int IMPORT_LOCK_CLASS_ID = 1;

    private static final String TRY_LOCK_DATA_SET = "SELECT pg_try_advisory_lock(?, hashtext(?))";

    private static final String UNLOCK_DATA_SET = "SELECT pg_advisory_unlock(?, hashtext(?))";

    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;
    private final DataSource dataSource;

    /**
     * Creates the data version operations.
     *
     * @param jdbcClient client for the data versions
     * @param transactionTemplate transactions for activating
     * @param dataSource source of the dedicated connections that hold the locks of the data sets
     */
    JdbcDataVersions(JdbcClient jdbcClient, TransactionTemplate transactionTemplate, DataSource dataSource) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient, "jdbcClient must not be null");
        this.transactionTemplate = Objects.requireNonNull(transactionTemplate, "transactionTemplate must not be null");
        this.dataSource = Objects.requireNonNull(dataSource, "dataSource must not be null");
    }

    /**
     * Takes a session advisory lock on a dedicated connection, which holds it until the lock is closed; if
     * the process dies, PostgreSQL releases it with the session.
     */
    @Override
    public Optional<SourceLock> tryLock(DataSetKey dataSetKey) {
        Connection connection = DataSourceUtils.getConnection(dataSource);
        JdbcClient lockClient = JdbcClient.create(new SingleConnectionDataSource(connection, true));
        boolean locked = false;
        try {
            locked = advisoryLock(lockClient, TRY_LOCK_DATA_SET, dataSetKey);
        } finally {
            if (!locked) {
                DataSourceUtils.releaseConnection(connection, dataSource);
            }
        }
        return locked ? Optional.of(() -> unlock(lockClient, connection, dataSetKey)) : Optional.empty();
    }

    @Override
    public long beginVersion(DataVersionMetadata metadata) {
        SourceDescription source = metadata.source();
        License license = source.license();
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient
                .sql(INSERT_VERSION)
                .param(1, source.sourceId(), Types.VARCHAR)
                .param(2, source.dataSet().name(), Types.VARCHAR)
                .param(3, license.id(), Types.VARCHAR)
                .param(4, license.name(), Types.VARCHAR)
                .param(5, license.url().toString(), Types.VARCHAR)
                .param(6, source.attributionText().orElse(null), Types.VARCHAR)
                .param(7, metadata.dataDate().date(), Types.DATE)
                .param(8, metadata.dataDate().kind().name(), Types.VARCHAR)
                .update(keyHolder, ID_COLUMN);
        return Objects.requireNonNull(keyHolder.getKeyAs(Long.class), "no id generated for data version");
    }

    /**
     * Supersedes and activates in one transaction.
     *
     * @throws IllegalStateException if the version is unknown or not in status IMPORTING
     */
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
    public int deleteOldVersions(DataSetKey dataSetKey) {
        return jdbcClient
                .sql(DELETE_OLD_VERSIONS)
                .param(dataSetKey.sourceId())
                .param(dataSetKey.dataSet().name())
                .update();
    }

    /**
     * Releases the lock and hands the connection back. Releasing never fails the import: if the unlock does
     * not succeed, the connection is aborted, so PostgreSQL ends its session and with it the lock, and a
     * pool never gets a connection that still holds the lock (#51 review).
     */
    private void unlock(JdbcClient lockClient, Connection connection, DataSetKey dataSetKey) {
        boolean unlocked = false;
        try {
            unlocked = advisoryLock(lockClient, UNLOCK_DATA_SET, dataSetKey);
        } catch (RuntimeException e) {
            LOG.warn("Releasing the import lock of source " + dataSetKey + " failed; aborting its connection", e);
        }
        if (unlocked) {
            DataSourceUtils.releaseConnection(connection, dataSource);
        } else {
            abort(connection, dataSetKey);
        }
    }

    private static void abort(Connection connection, DataSetKey dataSetKey) {
        try {
            connection.abort(Runnable::run);
        } catch (SQLException e) {
            LOG.warn("Aborting the lock connection of source " + dataSetKey + " failed", e);
        }
    }

    private static boolean advisoryLock(JdbcClient lockClient, String sql, DataSetKey dataSetKey) {
        return lockClient
                .sql(sql)
                .param(IMPORT_LOCK_CLASS_ID)
                .param(lockText(dataSetKey))
                .query(Boolean.class)
                .single();
    }

    private static String lockText(DataSetKey dataSetKey) {
        return dataSetKey.sourceId() + "/" + dataSetKey.dataSet().name();
    }
}
