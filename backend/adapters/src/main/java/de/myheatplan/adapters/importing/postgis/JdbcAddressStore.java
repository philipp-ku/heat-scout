package de.myheatplan.adapters.importing.postgis;

import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.address.AddressSearchText;
import de.myheatplan.usecases.importing.AddressStore;
import de.myheatplan.usecases.importing.DataSetKey;
import de.myheatplan.usecases.importing.DataVersionMetadata;
import de.myheatplan.usecases.importing.DataVersionStore;
import de.myheatplan.usecases.importing.ImportedAddress;
import de.myheatplan.usecases.importing.SourceLock;
import java.sql.Types;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Stores the address index in PostGIS through JDBC (ADR-0003): every batch is inserted with one JDBC batch in one
 * transaction, together with its search text normalised by {@link AddressSearchText}, and its point is transformed
 * to EPSG:4326 with {@code ST_Transform} (ADR-0005). The addresses of the active version are counted for the
 * plausibility check (#59).
 *
 * <p>Locks, data versions and their cleanup live in the shared table {@code data_version}, so they are delegated to
 * {@link JdbcDataVersions}, which touches only that table and the session advisory lock per data set; the
 * addresses of deleted versions go with them through {@code ON DELETE CASCADE} (ADR-0008, #58).
 */
public final class JdbcAddressStore implements AddressStore {

    private static final String INSERT_ADDRESS = """
            INSERT INTO address (data_version_id, city, source_key, street, house_number, house_number_suffix,
                                 postcode, district, borough, search_text, geom)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ST_Transform(ST_GeomFromWKB(?, ?), 4326))
            """;

    /** Has no row if the data set has no active version. */
    private static final String COUNT_ACTIVE_ADDRESSES = """
            SELECT count(a.id)::int
            FROM data_version v LEFT JOIN address a ON a.data_version_id = v.id
            WHERE v.source_id = ? AND v.data_set = ? AND v.status = 'ACTIVE'
            GROUP BY v.id
            """;

    private final JdbcClient jdbcClient;
    private final TransactionTemplate transactionTemplate;
    private final DataVersionStore dataVersions;

    /**
     * Creates the store.
     *
     * @param jdbcClient client for the data versions and addresses
     * @param transactionTemplate transactions for storing and activating
     * @param dataSource source of the dedicated connections that hold the locks of the data sets
     */
    public JdbcAddressStore(JdbcClient jdbcClient, TransactionTemplate transactionTemplate, DataSource dataSource) {
        this.jdbcClient = Objects.requireNonNull(jdbcClient, "jdbcClient must not be null");
        this.transactionTemplate = Objects.requireNonNull(transactionTemplate, "transactionTemplate must not be null");
        this.dataVersions = new JdbcDataVersions(jdbcClient, transactionTemplate, dataSource);
    }

    @Override
    public Optional<SourceLock> tryLock(DataSetKey dataSetKey) {
        return dataVersions.tryLock(dataSetKey);
    }

    @Override
    public long beginVersion(DataVersionMetadata metadata) {
        return dataVersions.beginVersion(metadata);
    }

    @Override
    public void storeAddresses(long versionId, List<ImportedAddress> batch) {
        if (batch.isEmpty()) {
            return;
        }
        transactionTemplate.executeWithoutResult(status -> insertAddresses(versionId, batch));
    }

    @Override
    public OptionalInt countActiveAddresses(DataSetKey dataSetKey) {
        return jdbcClient
                .sql(COUNT_ACTIVE_ADDRESSES)
                .param(dataSetKey.sourceId())
                .param(dataSetKey.dataSet().name())
                .query(Integer.class)
                .optional()
                .map(OptionalInt::of)
                .orElseGet(OptionalInt::empty);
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

    private void insertAddresses(long versionId, List<ImportedAddress> batch) {
        JdbcClient.BatchSpec insert = jdbcClient.sql(INSERT_ADDRESS).batch();
        for (ImportedAddress imported : batch) {
            Address address = imported.address();
            insert.entry(entry -> entry.param(1, versionId, Types.BIGINT)
                    .param(2, address.city().name(), Types.VARCHAR)
                    .param(3, address.sourceKey(), Types.VARCHAR)
                    .param(4, address.street(), Types.VARCHAR)
                    .param(5, address.houseNumber(), Types.INTEGER)
                    .param(6, address.houseNumberSuffix().orElse(null), Types.VARCHAR)
                    .param(7, address.postcode(), Types.VARCHAR)
                    .param(8, address.district(), Types.VARCHAR)
                    .param(9, address.borough(), Types.VARCHAR)
                    .param(10, AddressSearchText.of(address), Types.VARCHAR)
                    .param(11, imported.geometry().wkb(), Types.BINARY)
                    .param(12, imported.geometry().srid(), Types.INTEGER));
        }
        insert.update();
    }
}
