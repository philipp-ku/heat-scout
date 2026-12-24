package de.heatscout.adapters.importing.postgis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.tuple;

import de.heatscout.adapters.shared.postgis.PostgisContainers;
import de.heatscout.adapters.shared.postgis.PostgisSchema;
import de.heatscout.usecases.importing.DataDate;
import de.heatscout.usecases.importing.DataDateKind;
import de.heatscout.usecases.importing.DataSet;
import de.heatscout.usecases.importing.DataSetKey;
import de.heatscout.usecases.importing.DataVersionMetadata;
import de.heatscout.usecases.importing.License;
import de.heatscout.usecases.importing.SourceDescription;
import de.heatscout.usecases.importing.SourceLock;
import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostGIS integration test of the shared data version operations (#69, US-201, ADR-0008, #51, #58): the session
 * advisory lock per data set of a source (#119), beginning a version with its source metadata, activating and superseding, marking as
 * failed and deleting old versions. Independent of the content of a version: heat supply areas and addresses are
 * inserted with plain SQL only to check the {@code ON DELETE CASCADE} of the cleanup. The schema is applied without
 * Liquibase through {@link PostgisSchema}.
 */
@Testcontainers
class JdbcDataVersionsTest {

    private static final DataSetKey BERLIN_AREAS = new DataSetKey("DS-BER-01", DataSet.HEAT_SUPPLY_AREAS);
    private static final DataSetKey BERLIN_ADDRESSES = new DataSetKey("DS-BER-02", DataSet.ADDRESSES);
    /** Artificial second data set of the source DS-BER-01 (#119). */
    private static final DataSetKey BERLIN_01_ADDRESSES = new DataSetKey("DS-BER-01", DataSet.ADDRESSES);

    private static final String HAMBURG_TARGET = "DS-HH-04";
    private static final long UNKNOWN_VERSION_ID = 999_999L;

    private static final License ZERO_LICENSE = new License(
            "dl-de/zero-2-0",
            "Datenlizenz Deutschland – Zero – Version 2.0",
            URI.create("https://www.govdata.de/dl-de/zero-2-0"));
    private static final License BY_LICENSE = new License(
            "dl-de/by-2-0",
            "Datenlizenz Deutschland – Namensnennung – Version 2.0",
            URI.create("https://www.govdata.de/dl-de/by-2-0"));
    private static final String HAMBURG_ATTRIBUTION =
            "Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft";
    private static final LocalDate IMPORT_DATE = LocalDate.of(2026, 12, 20);
    private static final LocalDate REVISION_DATE = LocalDate.of(2027, 1, 1);

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static DataSource dataSource;
    private static JdbcClient jdbc;
    private static TransactionTemplate transactionTemplate;

    private JdbcDataVersions dataVersions;

    @BeforeAll
    static void createSchema() {
        PostgisSchema.apply(POSTGIS);
        dataSource = new DriverManagerDataSource(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
        jdbc = JdbcClient.create(dataSource);
        transactionTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
    }

    @BeforeEach
    void cleanTables() {
        jdbc.sql("TRUNCATE data_version RESTART IDENTITY CASCADE").update();
        dataVersions = newDataVersions();
    }

    // --- constructor ---

    @Test
    void given_a_null_jdbc_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new JdbcDataVersions(null, transactionTemplate, dataSource));
    }

    @Test
    void given_a_null_transaction_template_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new JdbcDataVersions(jdbc, null, dataSource));
    }

    @Test
    void given_a_null_data_source_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new JdbcDataVersions(jdbc, transactionTemplate, null));
    }

    // --- tryLock: one import run per source at a time (#51) ---

    @Test
    void given_an_unlocked_source_when_locking_it_then_the_lock_is_granted_and_postgresql_holds_one_advisory_lock() {
        Optional<SourceLock> lock = dataVersions.tryLock(BERLIN_ADDRESSES);

        assertThat(lock).isPresent();
        assertThat(grantedAdvisoryLocks()).isEqualTo(1);
        lock.orElseThrow().close();
    }

    @Test
    void given_a_source_locked_by_one_process_when_another_process_tries_to_lock_it_then_the_lock_is_not_granted() {
        JdbcDataVersions otherProcess = newDataVersions();

        try (SourceLock lock = dataVersions.tryLock(BERLIN_ADDRESSES).orElseThrow()) {
            assertThat(otherProcess.tryLock(BERLIN_ADDRESSES)).isEmpty();
        }
    }

    @Test
    void given_a_locked_source_when_another_source_is_locked_at_the_same_time_then_the_lock_is_granted() {
        JdbcDataVersions otherProcess = newDataVersions();

        try (SourceLock addressLock = dataVersions.tryLock(BERLIN_ADDRESSES).orElseThrow()) {
            Optional<SourceLock> areaLock = otherProcess.tryLock(BERLIN_AREAS);

            assertThat(areaLock).isPresent();
            areaLock.orElseThrow().close();
        }
    }

    @Test
    void given_a_released_lock_when_the_source_is_locked_again_then_the_lock_is_granted_and_none_was_left_behind() {
        JdbcDataVersions otherProcess = newDataVersions();
        dataVersions.tryLock(BERLIN_ADDRESSES).orElseThrow().close();

        assertThat(grantedAdvisoryLocks()).as("advisory locks after release").isZero();
        Optional<SourceLock> again = otherProcess.tryLock(BERLIN_ADDRESSES);
        assertThat(again).isPresent();
        again.orElseThrow().close();
    }

    @Test
    void
            given_a_lock_whose_connection_was_lost_when_released_then_it_does_not_fail_and_the_source_can_be_locked_again() {
        SourceLock lock = dataVersions.tryLock(BERLIN_ADDRESSES).orElseThrow();
        terminateBackendsHoldingAdvisoryLocks();

        assertThatCode(lock::close).doesNotThrowAnyException();
        assertThat(grantedAdvisoryLocks()).as("advisory locks after release").isZero();
        Optional<SourceLock> again = newDataVersions().tryLock(BERLIN_ADDRESSES);
        assertThat(again).isPresent();
        again.orElseThrow().close();
    }

    // --- tryLock with several data sets of one source (#119 criterion 3) ---

    @Test
    void given_a_locked_data_set_when_another_data_set_of_the_same_source_is_locked_then_both_locks_are_held() {
        JdbcDataVersions otherProcess = newDataVersions();

        try (SourceLock areaLock = dataVersions.tryLock(BERLIN_AREAS).orElseThrow()) {
            Optional<SourceLock> addressLock = otherProcess.tryLock(BERLIN_01_ADDRESSES);

            assertThat(addressLock).as("lock of the other data set").isPresent();
            assertThat(grantedAdvisoryLocks()).isEqualTo(2);
            addressLock.orElseThrow().close();
        }
        assertThat(grantedAdvisoryLocks()).as("advisory locks after release").isZero();
    }

    @Test
    void given_two_locked_data_sets_of_a_source_when_each_is_locked_again_then_neither_lock_is_granted_twice() {
        JdbcDataVersions otherProcess = newDataVersions();

        try (SourceLock areaLock = dataVersions.tryLock(BERLIN_AREAS).orElseThrow()) {
            Optional<SourceLock> addressLock = dataVersions.tryLock(BERLIN_01_ADDRESSES);
            assertThat(addressLock).as("lock of the other data set").isPresent();
            try (SourceLock held = addressLock.orElseThrow()) {
                assertThat(otherProcess.tryLock(BERLIN_AREAS)).isEmpty();
                assertThat(otherProcess.tryLock(BERLIN_01_ADDRESSES)).isEmpty();
            }
        }
    }

    // --- beginVersion ---

    @Test
    void given_two_data_sets_of_a_source_when_beginning_a_version_of_each_then_each_version_stores_its_data_set() {
        long areas = dataVersions.beginVersion(metadataOf(BERLIN_AREAS));
        long addresses = dataVersions.beginVersion(metadataOf(BERLIN_01_ADDRESSES));

        assertThat(jdbc.sql("SELECT id, source_id, data_set FROM data_version ORDER BY id")
                        .query((rs, rowNum) -> tuple(rs.getLong(1), rs.getString(2), rs.getString(3)))
                        .list())
                .containsExactly(
                        tuple(areas, "DS-BER-01", "HEAT_SUPPLY_AREAS"), tuple(addresses, "DS-BER-01", "ADDRESSES"));
    }

    @Test
    void given_a_source_when_beginning_a_version_then_an_importing_row_without_activation_time_is_created() {
        long versionId = dataVersions.beginVersion(addressMetadata());

        assertThat(jdbc.sql("SELECT source_id, status, activated_at FROM data_version WHERE id = ?")
                        .param(versionId)
                        .query((rs, rowNum) -> tuple(rs.getString(1), rs.getString(2), rs.getObject(3)))
                        .list())
                .containsExactly(tuple(BERLIN_ADDRESSES.sourceId(), "IMPORTING", null));
    }

    @Test
    void
            given_metadata_without_attribution_when_beginning_a_version_then_license_data_date_and_kind_are_stored_and_attribution_is_null() {
        long versionId = dataVersions.beginVersion(addressMetadata());

        assertThat(metadataColumnsOf(versionId))
                .containsExactly(tuple(
                        BERLIN_ADDRESSES.sourceId(),
                        "dl-de/zero-2-0",
                        "Datenlizenz Deutschland – Zero – Version 2.0",
                        "https://www.govdata.de/dl-de/zero-2-0",
                        null,
                        IMPORT_DATE,
                        "IMPORT_DATE"));
    }

    @Test
    void
            given_metadata_with_an_attribution_and_a_revision_date_when_beginning_a_version_then_both_are_stored_with_the_license() {
        DataVersionMetadata hamburg = new DataVersionMetadata(
                new SourceDescription(
                        HAMBURG_TARGET, DataSet.HEAT_SUPPLY_AREAS, BY_LICENSE, Optional.of(HAMBURG_ATTRIBUTION)),
                new DataDate(REVISION_DATE, DataDateKind.REVISION_DATE));

        long versionId = dataVersions.beginVersion(hamburg);

        assertThat(metadataColumnsOf(versionId))
                .containsExactly(tuple(
                        HAMBURG_TARGET,
                        "dl-de/by-2-0",
                        "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                        "https://www.govdata.de/dl-de/by-2-0",
                        HAMBURG_ATTRIBUTION,
                        REVISION_DATE,
                        "REVISION_DATE"));
    }

    @Test
    void given_two_versions_begun_one_after_the_other_when_comparing_their_ids_then_the_second_is_greater() {
        long first = dataVersions.beginVersion(addressMetadata());
        long second = dataVersions.beginVersion(addressMetadata());

        assertThat(second).isGreaterThan(first);
        assertThat(versionIdsOf(BERLIN_ADDRESSES)).containsExactly(first, second);
    }

    // --- activate ---

    @Test
    void given_an_importing_version_when_activated_then_it_is_active_with_an_activation_time() {
        long versionId = dataVersions.beginVersion(addressMetadata());

        dataVersions.activate(versionId);

        assertThat(statusOf(versionId)).isEqualTo("ACTIVE");
        assertThat(jdbc.sql("SELECT activated_at IS NOT NULL FROM data_version WHERE id = ?")
                        .param(versionId)
                        .query(Boolean.class)
                        .single())
                .isTrue();
    }

    @Test
    void given_an_active_version_when_a_second_version_of_the_same_source_is_activated_then_the_first_is_superseded() {
        long first = activeVersion(BERLIN_ADDRESSES);
        long second = dataVersions.beginVersion(metadataOf(BERLIN_ADDRESSES));

        dataVersions.activate(second);

        assertThat(statusOf(first)).isEqualTo("SUPERSEDED");
        assertThat(statusOf(second)).isEqualTo("ACTIVE");
    }

    @Test
    void given_an_active_version_of_another_source_when_activating_then_it_stays_active() {
        long areas = activeVersion(BERLIN_AREAS);
        long firstAddresses = activeVersion(BERLIN_ADDRESSES);
        long secondAddresses = dataVersions.beginVersion(metadataOf(BERLIN_ADDRESSES));

        dataVersions.activate(secondAddresses);

        assertThat(statusOf(areas)).isEqualTo("ACTIVE");
        assertThat(statusOf(firstAddresses)).isEqualTo("SUPERSEDED");
        assertThat(statusOf(secondAddresses)).isEqualTo("ACTIVE");
    }

    /** #119 criterion 2. */
    @Test
    void
            given_active_versions_of_two_data_sets_when_a_new_version_of_one_is_activated_then_only_its_own_is_superseded() {
        long areas = activeVersion(BERLIN_AREAS);
        long firstAddresses = activeVersion(BERLIN_01_ADDRESSES);
        long secondAddresses = dataVersions.beginVersion(metadataOf(BERLIN_01_ADDRESSES));

        dataVersions.activate(secondAddresses);

        assertThat(statusOf(areas)).as("other data set of the source").isEqualTo("ACTIVE");
        assertThat(statusOf(firstAddresses)).isEqualTo("SUPERSEDED");
        assertThat(statusOf(secondAddresses)).isEqualTo("ACTIVE");
    }

    @Test
    void given_a_failed_version_when_activated_then_it_fails_and_the_previous_version_stays_active() {
        long active = activeVersion(BERLIN_ADDRESSES);
        long failed = failedVersion(BERLIN_ADDRESSES);

        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> dataVersions.activate(failed));

        assertThat(statusOf(active)).isEqualTo("ACTIVE");
        assertThat(statusOf(failed)).isEqualTo("FAILED");
    }

    @Test
    void given_an_unknown_version_id_when_activated_then_it_fails_and_the_previous_version_stays_active() {
        long active = activeVersion(BERLIN_ADDRESSES);

        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> dataVersions.activate(UNKNOWN_VERSION_ID));

        assertThat(statusOf(active)).isEqualTo("ACTIVE");
    }

    // --- markFailed ---

    @Test
    void given_an_importing_version_when_marked_failed_then_it_is_failed_and_the_active_version_stays_active() {
        long active = activeVersion(BERLIN_ADDRESSES);
        long importing = dataVersions.beginVersion(metadataOf(BERLIN_ADDRESSES));

        dataVersions.markFailed(importing);

        assertThat(statusOf(importing)).isEqualTo("FAILED");
        assertThat(statusOf(active)).isEqualTo("ACTIVE");
    }

    // --- deleteOldVersions (#58) ---

    @Test
    void
            given_active_superseded_failed_and_orphaned_versions_when_deleting_old_versions_then_active_newest_superseded_and_newest_failed_remain() {
        History history = historyOf(BERLIN_ADDRESSES);

        dataVersions.deleteOldVersions(BERLIN_ADDRESSES);

        assertThat(versionsOf(BERLIN_ADDRESSES))
                .containsExactlyInAnyOrder(
                        tuple(history.newestSuperseded(), "SUPERSEDED"),
                        tuple(history.newestFailed(), "FAILED"),
                        tuple(history.active(), "ACTIVE"));
    }

    @Test
    void
            given_active_superseded_failed_and_orphaned_versions_when_deleting_old_versions_then_the_number_of_deleted_versions_is_returned() {
        historyOf(BERLIN_ADDRESSES);

        int deleted = dataVersions.deleteOldVersions(BERLIN_ADDRESSES);

        assertThat(deleted)
                .as("two older SUPERSEDED, one older FAILED, one orphaned IMPORTING")
                .isEqualTo(4);
    }

    @Test
    void given_only_an_active_version_when_deleting_old_versions_then_nothing_is_deleted_and_zero_is_returned() {
        long active = activeVersion(BERLIN_ADDRESSES);

        int deleted = dataVersions.deleteOldVersions(BERLIN_ADDRESSES);

        assertThat(deleted).isZero();
        assertThat(versionsOf(BERLIN_ADDRESSES)).containsExactly(tuple(active, "ACTIVE"));
    }

    @Test
    void given_exactly_one_superseded_and_one_failed_version_when_deleting_old_versions_then_both_stay() {
        long superseded = activeVersion(BERLIN_ADDRESSES);
        long failed = failedVersion(BERLIN_ADDRESSES);
        long active = activeVersion(BERLIN_ADDRESSES);

        int deleted = dataVersions.deleteOldVersions(BERLIN_ADDRESSES);

        assertThat(deleted).isZero();
        assertThat(versionsOf(BERLIN_ADDRESSES))
                .containsExactlyInAnyOrder(
                        tuple(superseded, "SUPERSEDED"), tuple(failed, "FAILED"), tuple(active, "ACTIVE"));
    }

    @Test
    void given_old_and_orphaned_versions_of_another_source_when_deleting_old_versions_then_they_are_untouched() {
        History other = historyOf(BERLIN_AREAS);
        historyOf(BERLIN_ADDRESSES);

        int deleted = dataVersions.deleteOldVersions(BERLIN_ADDRESSES);

        assertThat(deleted).isEqualTo(4);
        assertThat(versionIdsOf(BERLIN_AREAS)).containsExactlyElementsOf(other.all());
    }

    /**
     * #119 criterion 4. The versions of the other data set are newer, so they must neither be deleted nor count as
     * the newest superseded or failed version of the cleaned up data set.
     */
    @Test
    void
            given_newer_versions_in_every_status_of_another_data_set_of_the_source_when_deleting_old_versions_then_only_own_old_versions_are_deleted() {
        History cleanedUp = historyOf(BERLIN_AREAS);
        History other = historyOf(BERLIN_01_ADDRESSES);
        List<Long> expected = new ArrayList<>(other.all());
        expected.addAll(List.of(cleanedUp.newestSuperseded(), cleanedUp.newestFailed(), cleanedUp.active()));

        int deleted = dataVersions.deleteOldVersions(BERLIN_AREAS);

        assertThat(versionIdsOf(BERLIN_AREAS)).containsExactlyInAnyOrderElementsOf(expected);
        assertThat(deleted).isEqualTo(4);
    }

    @Test
    void
            given_versions_with_heat_supply_areas_and_addresses_when_deleting_old_versions_then_the_rows_of_deleted_versions_are_gone_and_the_others_stay() {
        History addresses = historyOf(BERLIN_ADDRESSES);
        History areas = historyOf(BERLIN_AREAS);
        for (long versionId : addresses.all()) {
            insertAddress(versionId);
        }
        for (long versionId : areas.all()) {
            insertArea(versionId);
        }
        dataVersions.deleteOldVersions(BERLIN_AREAS);

        dataVersions.deleteOldVersions(BERLIN_ADDRESSES);

        assertThat(jdbc.sql("SELECT data_version_id FROM address")
                        .query(Long.class)
                        .list())
                .containsExactlyInAnyOrder(addresses.active(), addresses.newestSuperseded(), addresses.newestFailed());
        assertThat(jdbc.sql("SELECT data_version_id FROM heat_supply_area")
                        .query(Long.class)
                        .list())
                .containsExactlyInAnyOrder(areas.active(), areas.newestSuperseded(), areas.newestFailed());
    }

    // --- helpers ---

    private static JdbcDataVersions newDataVersions() {
        return new JdbcDataVersions(jdbc, transactionTemplate, dataSource);
    }

    private static DataVersionMetadata addressMetadata() {
        return metadataOf(BERLIN_ADDRESSES);
    }

    private static DataVersionMetadata metadataOf(DataSetKey key) {
        return new DataVersionMetadata(
                new SourceDescription(key.sourceId(), key.dataSet(), ZERO_LICENSE, Optional.empty()),
                new DataDate(IMPORT_DATE, DataDateKind.IMPORT_DATE));
    }

    private long activeVersion(DataSetKey key) {
        long versionId = dataVersions.beginVersion(metadataOf(key));
        dataVersions.activate(versionId);
        return versionId;
    }

    private long failedVersion(DataSetKey key) {
        long versionId = dataVersions.beginVersion(metadataOf(key));
        dataVersions.markFailed(versionId);
        return versionId;
    }

    /**
     * Three superseded versions, two failed ones, the active one and an orphaned IMPORTING one of a crashed run, in
     * this order of their ids.
     */
    private History historyOf(DataSetKey key) {
        long oldestSuperseded = activeVersion(key);
        long olderSuperseded = activeVersion(key);
        long newestSuperseded = activeVersion(key);
        long olderFailed = failedVersion(key);
        long newestFailed = failedVersion(key);
        long active = activeVersion(key);
        long orphan = dataVersions.beginVersion(metadataOf(key));
        return new History(
                List.of(oldestSuperseded, olderSuperseded, newestSuperseded, olderFailed, newestFailed, active, orphan),
                newestSuperseded,
                newestFailed,
                active);
    }

    /** All version ids of one source in order of creation, and the ones the cleanup must keep. */
    private record History(List<Long> all, long newestSuperseded, long newestFailed, long active) {}

    private static void insertAddress(long versionId) {
        jdbc.sql("""
                        INSERT INTO address (data_version_id, city, source_key, street, house_number, postcode,
                                             district, borough, search_text, geom)
                        VALUES (?, 'BERLIN', '0000144008', 'Rathausstraße', 15, '10178', 'Mitte', 'Mitte',
                                'rathausstr 15 10178 mitte', ST_SetSRID(ST_MakePoint(13.409, 52.518), 4326))
                        """).param(versionId).update();
    }

    private static void insertArea(long versionId) {
        jdbc.sql("""
                        INSERT INTO heat_supply_area (data_version_id, city, area_key, geom)
                        VALUES (?, 'BERLIN', '0100980021000400', ST_Multi(ST_MakeEnvelope(13.40, 52.51, 13.41, 52.52, 4326)))
                        """).param(versionId).update();
    }

    private static String statusOf(long versionId) {
        return jdbc.sql("SELECT status FROM data_version WHERE id = ?")
                .param(versionId)
                .query(String.class)
                .single();
    }

    /** All versions of the source of the key, regardless of their data set. */
    private static List<Long> versionIdsOf(DataSetKey key) {
        return jdbc.sql("SELECT id FROM data_version WHERE source_id = ? ORDER BY id")
                .param(key.sourceId())
                .query(Long.class)
                .list();
    }

    /** All versions of the source of the key, regardless of their data set. */
    private static List<Tuple> versionsOf(DataSetKey key) {
        return jdbc.sql("SELECT id, status FROM data_version WHERE source_id = ?")
                .param(key.sourceId())
                .query((rs, rowNum) -> tuple(rs.getLong(1), rs.getString(2)))
                .list();
    }

    private static List<Tuple> metadataColumnsOf(long versionId) {
        return jdbc.sql("""
                        SELECT source_id, license_id, license_name, license_url, attribution_text,
                               data_date, data_date_kind
                        FROM data_version WHERE id = ?
                        """)
                .param(versionId)
                .query((rs, rowNum) -> tuple(
                        rs.getString(1),
                        rs.getString(2),
                        rs.getString(3),
                        rs.getString(4),
                        rs.getString(5),
                        rs.getObject(6, LocalDate.class),
                        rs.getString(7)))
                .list();
    }

    private static long grantedAdvisoryLocks() {
        return jdbc.sql("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND granted")
                .query(Long.class)
                .single();
    }

    private static void terminateBackendsHoldingAdvisoryLocks() {
        jdbc.sql("SELECT pg_terminate_backend(pid) FROM pg_locks WHERE locktype = 'advisory' AND granted")
                .query(Boolean.class)
                .list();
    }
}
