package de.myheatplan.adapters.importing.postgis;

import static de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures.RATHAUSSTRASSE_15_EASTING;
import static de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures.RATHAUSSTRASSE_15_NORTHING;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_1;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.RATHAUSMARKT_1_EASTING;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.RATHAUSMARKT_1_LATITUDE;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.RATHAUSMARKT_1_LONGITUDE;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.RATHAUSMARKT_1_NORTHING;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.adapters.shared.postgis.PostgisSchema;
import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.address.AddressSearchText;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.importing.AddressStore;
import de.myheatplan.usecases.importing.AreaGeometry;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.DataSetKey;
import de.myheatplan.usecases.importing.DataVersionMetadata;
import de.myheatplan.usecases.importing.ImportedAddress;
import de.myheatplan.usecases.importing.SourceDescription;
import de.myheatplan.usecases.importing.SourceLock;
import java.net.URI;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.io.WKBWriter;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostGIS integration test of the address persistence adapter (#69, US-201, ADR-0005, ADR-0008): addresses are
 * stored page by page into one data version with their normalised search text and their point transformed from
 * EPSG:25833 (Berlin, #69) or EPSG:25832 (Hamburg, #70) to EPSG:4326, the version switch and cleanup of the data version flow apply, the active addresses are
 * counted for the drop check, and the {@code pg_trgm} index serves a type-ahead search. The schema is applied
 * without Liquibase through {@link PostgisSchema}.
 */
@Testcontainers
class JdbcAddressStoreTest {

    private static final DataSetKey BERLIN_ADDRESSES = new DataSetKey("DS-BER-02", DataSet.ADDRESSES);
    private static final DataSetKey HAMBURG_ADDRESSES = new DataSetKey("DS-HH-05", DataSet.ADDRESSES);
    private static final DataSetKey BERLIN_01_AREAS = new DataSetKey("DS-BER-01", DataSet.HEAT_SUPPLY_AREAS);
    /** Artificial second data set of the source DS-BER-01 (#119). */
    private static final DataSetKey BERLIN_01_ADDRESSES = new DataSetKey("DS-BER-01", DataSet.ADDRESSES);

    private static final int SOURCE_SRID = 25833;
    private static final int HAMBURG_SOURCE_SRID = 25832;
    private static final License ZERO_LICENSE = new License(
            "dl-de/zero-2-0",
            "Datenlizenz Deutschland – Zero – Version 2.0",
            URI.create("https://www.govdata.de/dl-de/zero-2-0"));
    private static final LocalDate IMPORT_DATE = LocalDate.of(2026, 12, 20);

    /** Rotes Rathaus, roughly; only to catch swapped axes or a missing transformation, not as a reference value. */
    private static final double ROTES_RATHAUS_LONGITUDE = 13.409;

    private static final double ROTES_RATHAUS_LATITUDE = 52.518;
    private static final double ROUGH_TOLERANCE_DEGREES = 0.005;
    /** #69 criterion 1 as agreed in the plan: within 1 m of the expected coordinate. */
    private static final double TOLERANCE_METRES = 1.0;

    private static final Pattern INDEX_IN_PLAN = Pattern.compile("Index Scan on (\\S+)");

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static DataSource dataSource;
    private static JdbcClient jdbc;
    private static TransactionTemplate transactionTemplate;

    private AddressStore store;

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
        store = newStore();
    }

    // --- constructor ---

    @Test
    void given_a_null_jdbc_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new JdbcAddressStore(null, transactionTemplate, dataSource));
    }

    @Test
    void given_a_null_transaction_template_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new JdbcAddressStore(jdbc, null, dataSource));
    }

    @Test
    void given_a_null_data_source_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new JdbcAddressStore(jdbc, transactionTemplate, null));
    }

    // --- #69 criterion 1: store and activate ---

    @Test
    void given_two_pages_stored_into_one_version_when_activated_then_all_address_fields_are_in_the_active_version() {
        long versionId = store.beginVersion(metadataOf(BERLIN_ADDRESSES));
        store.storeAddresses(versionId, List.of(werderstrasse20(), werderstrasse20a()));
        store.storeAddresses(versionId, List.of(rathausstrasse15()));

        store.activate(versionId);

        assertThat(statusOf(versionId)).isEqualTo("ACTIVE");
        assertThat(jdbc.sql("""
                        SELECT city, source_key, street, house_number, coalesce(house_number_suffix, ''),
                               postcode, district, borough
                        FROM address WHERE data_version_id = ? ORDER BY source_key
                        """)
                        .param(versionId)
                        .query((rs, rowNum) -> tuple(
                                rs.getString(1),
                                rs.getString(2),
                                rs.getString(3),
                                rs.getInt(4),
                                rs.getString(5),
                                rs.getString(6),
                                rs.getString(7),
                                rs.getString(8)))
                        .list())
                .containsExactly(
                        tuple("BERLIN", "0000000001", "Werderstraße", 20, "", "13587", "Hakenfelde", "Spandau"),
                        tuple("BERLIN", "0000000002", "Werderstraße", 20, "A", "13587", "Hakenfelde", "Spandau"),
                        tuple("BERLIN", "0000144008", "Rathausstraße", 15, "", "10178", "Mitte", "Mitte"));
    }

    @Test
    void given_stored_addresses_when_read_back_then_the_search_text_is_the_normalised_address() {
        long versionId = store.beginVersion(metadataOf(BERLIN_ADDRESSES));
        List<ImportedAddress> addresses = List.of(werderstrasse20(), werderstrasse20a(), rathausstrasse15());

        store.storeAddresses(versionId, addresses);

        assertThat(jdbc.sql("SELECT source_key, search_text FROM address WHERE data_version_id = ? ORDER BY 1")
                        .param(versionId)
                        .query((rs, rowNum) -> tuple(rs.getString(1), rs.getString(2)))
                        .list())
                .containsExactly(
                        tuple(
                                "0000000001",
                                AddressSearchText.of(werderstrasse20().address())),
                        tuple(
                                "0000000002",
                                AddressSearchText.of(werderstrasse20a().address())),
                        tuple(
                                "0000144008",
                                AddressSearchText.of(rathausstrasse15().address())));
        assertThat(searchTextOf("0000144008")).isEqualTo("rathausstr 15 10178 mitte");
    }

    @Test
    void given_an_empty_batch_when_stored_then_nothing_is_stored_and_the_version_stays_importing() {
        long versionId = store.beginVersion(metadataOf(BERLIN_ADDRESSES));

        store.storeAddresses(versionId, List.of());

        assertThat(addressCountOf(versionId)).isZero();
        assertThat(statusOf(versionId)).isEqualTo("IMPORTING");
    }

    @Test
    void given_a_source_when_beginning_a_version_then_an_importing_row_with_its_metadata_is_created() {
        long versionId = store.beginVersion(metadataOf(BERLIN_ADDRESSES));

        assertThat(jdbc.sql("SELECT source_id, status, license_id, data_date FROM data_version WHERE id = ?")
                        .param(versionId)
                        .query((rs, rowNum) -> tuple(
                                rs.getString(1), rs.getString(2), rs.getString(3), rs.getObject(4, LocalDate.class)))
                        .list())
                .containsExactly(tuple(BERLIN_ADDRESSES.sourceId(), "IMPORTING", ZERO_LICENSE.id(), IMPORT_DATE));
    }

    // --- #69 criterion 1: point geometry in EPSG:4326 (ADR-0005) ---

    @Test
    void
            given_rathausstrasse_15_in_epsg_25833_when_stored_then_it_is_a_point_in_epsg_4326_within_1_m_of_its_position() {
        long versionId = store.beginVersion(metadataOf(BERLIN_ADDRESSES));

        store.storeAddresses(versionId, List.of(rathausstrasse15()));

        Tuple stored = jdbc.sql("""
                        SELECT ST_SRID(a.geom), GeometryType(a.geom), ST_X(a.geom), ST_Y(a.geom),
                               ST_Distance(a.geom::geography,
                                   ST_Transform(ST_SetSRID(ST_MakePoint(?, ?), 25833), 4326)::geography)
                        FROM address a WHERE a.data_version_id = ? AND a.source_key = '0000144008'
                        """)
                .param(RATHAUSSTRASSE_15_EASTING)
                .param(RATHAUSSTRASSE_15_NORTHING)
                .param(versionId)
                .query((rs, rowNum) ->
                        tuple(rs.getInt(1), rs.getString(2), rs.getDouble(3), rs.getDouble(4), rs.getDouble(5)))
                .single();
        Object[] values = stored.toArray();
        assertThat(values[0]).as("SRID").isEqualTo(4326);
        assertThat(values[1]).as("geometry type").isEqualTo("POINT");
        assertThat((double) values[2])
                .as("longitude")
                .isCloseTo(ROTES_RATHAUS_LONGITUDE, within(ROUGH_TOLERANCE_DEGREES));
        assertThat((double) values[3])
                .as("latitude")
                .isCloseTo(ROTES_RATHAUS_LATITUDE, within(ROUGH_TOLERANCE_DEGREES));
        assertThat((double) values[4])
                .as("distance in metres to the EPSG:25833 position transformed by PostGIS")
                .isLessThan(TOLERANCE_METRES);
    }

    // --- #70 criterion 1: Hamburg point in EPSG:25832 stored in EPSG:4326 (ADR-0005) ---

    @Test
    void
            given_rathausmarkt_1_in_epsg_25832_when_stored_then_it_is_a_point_in_epsg_4326_within_1_m_of_the_independently_computed_position() {
        long versionId = store.beginVersion(metadataOf(HAMBURG_ADDRESSES));

        store.storeAddresses(versionId, List.of(rathausmarkt1()));

        Tuple stored = jdbc.sql("""
                        SELECT ST_SRID(a.geom), GeometryType(a.geom), a.city,
                               ST_Distance(a.geom::geography, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography)
                        FROM address a WHERE a.data_version_id = ? AND a.source_key = ?
                        """)
                .param(RATHAUSMARKT_1_LONGITUDE)
                .param(RATHAUSMARKT_1_LATITUDE)
                .param(versionId)
                .param(KEY_RATHAUSMARKT_1)
                .query((rs, rowNum) -> tuple(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getDouble(4)))
                .single();
        Object[] values = stored.toArray();
        assertThat(values[0]).as("SRID").isEqualTo(4326);
        assertThat(values[1]).as("geometry type").isEqualTo("POINT");
        assertThat(values[2]).as("city").isEqualTo("HAMBURG");
        assertThat((double) values[3])
                .as("distance in metres to the independently computed WGS 84 position")
                .isLessThan(TOLERANCE_METRES);
    }

    @Test
    void given_active_berlin_and_hamburg_address_versions_when_counting_each_then_only_its_own_addresses_are_counted() {
        activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        activeVersionWith(HAMBURG_ADDRESSES, List.of(rathausmarkt1(), hamburgAddress("02;1;01;102;0102;R0530;2", 2)));

        assertThat(store.countActiveAddresses(BERLIN_ADDRESSES)).isEqualTo(OptionalInt.of(3));
        assertThat(store.countActiveAddresses(HAMBURG_ADDRESSES)).isEqualTo(OptionalInt.of(2));
    }

    @Test
    void
            given_old_berlin_and_hamburg_address_versions_when_cleaning_up_hamburg_then_the_berlin_versions_are_untouched() {
        long berlinFirst = activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        long berlinSecond = activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        long berlinThird = activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        long hamburgFirst = activeVersionWith(HAMBURG_ADDRESSES, List.of(rathausmarkt1()));
        long hamburgSecond = activeVersionWith(HAMBURG_ADDRESSES, List.of(rathausmarkt1()));
        long hamburgThird = activeVersionWith(HAMBURG_ADDRESSES, List.of(rathausmarkt1()));

        int deleted = store.deleteOldVersions(HAMBURG_ADDRESSES);

        assertThat(deleted).isEqualTo(1);
        assertThat(versionIdsOf(HAMBURG_ADDRESSES)).containsExactly(hamburgSecond, hamburgThird);
        assertThat(addressCountOf(hamburgFirst)).isZero();
        assertThat(versionIdsOf(BERLIN_ADDRESSES)).containsExactly(berlinFirst, berlinSecond, berlinThird);
        assertThat(addressCountOf(berlinFirst)).isEqualTo(3);
    }

    // --- #69 criterion 3 / #59: count of the active version ---

    @Test
    void given_no_version_of_the_source_when_counting_active_addresses_then_it_is_empty() {
        assertThat(store.countActiveAddresses(BERLIN_ADDRESSES)).isEmpty();
    }

    @Test
    void given_an_active_version_with_three_addresses_and_a_newer_importing_one_when_counting_then_it_is_three() {
        activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        long importing = store.beginVersion(metadataOf(BERLIN_ADDRESSES));
        store.storeAddresses(importing, List.of(rathausstrasse15()));

        assertThat(store.countActiveAddresses(BERLIN_ADDRESSES)).isEqualTo(OptionalInt.of(3));
    }

    @Test
    void given_only_versions_that_are_not_active_when_counting_active_addresses_then_it_is_empty() {
        long importing = store.beginVersion(metadataOf(BERLIN_ADDRESSES));
        store.storeAddresses(importing, threeAddresses());
        long failed = store.beginVersion(metadataOf(BERLIN_ADDRESSES));
        store.storeAddresses(failed, threeAddresses());
        store.markFailed(failed);

        assertThat(store.countActiveAddresses(BERLIN_ADDRESSES)).isEmpty();
    }

    @Test
    void given_active_versions_of_two_sources_when_counting_one_of_them_then_only_its_addresses_are_counted() {
        activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        activeVersionWith(HAMBURG_ADDRESSES, List.of(rathausstrasse15()));

        assertThat(store.countActiveAddresses(HAMBURG_ADDRESSES)).isEqualTo(OptionalInt.of(1));
    }

    // --- #119 criterion 5: only the active version of the same data set counts ---

    @Test
    void given_active_versions_of_two_data_sets_of_a_source_when_counting_one_then_only_its_addresses_are_counted() {
        activeVersionWith(BERLIN_01_ADDRESSES, threeAddresses());
        activeVersionWith(BERLIN_01_AREAS, List.of(rathausstrasse15()));

        assertThat(store.countActiveAddresses(BERLIN_01_ADDRESSES)).isEqualTo(OptionalInt.of(3));
    }

    @Test
    void given_only_another_data_set_of_the_source_is_active_when_counting_active_addresses_then_it_is_empty() {
        activeVersionWith(BERLIN_01_AREAS, threeAddresses());

        assertThat(store.countActiveAddresses(BERLIN_01_ADDRESSES)).isEmpty();
    }

    // --- #69 criterion 3: version switch, failed versions, cleanup and cascade (ADR-0008, #58) ---

    @Test
    void given_an_active_version_when_a_second_version_is_activated_then_the_first_is_superseded() {
        long first = activeVersionWith(BERLIN_ADDRESSES, threeAddresses());

        long second = activeVersionWith(BERLIN_ADDRESSES, threeAddresses());

        assertThat(statusOf(first)).isEqualTo("SUPERSEDED");
        assertThat(statusOf(second)).isEqualTo("ACTIVE");
    }

    @Test
    void given_an_importing_version_when_marked_failed_then_it_is_failed_and_the_active_version_stays_active() {
        long active = activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        long importing = store.beginVersion(metadataOf(BERLIN_ADDRESSES));
        store.storeAddresses(importing, List.of(rathausstrasse15()));

        store.markFailed(importing);

        assertThat(statusOf(importing)).isEqualTo("FAILED");
        assertThat(statusOf(active)).isEqualTo("ACTIVE");
        assertThat(addressCountOf(importing))
                .as("addresses kept in the failed version")
                .isEqualTo(1);
    }

    @Test
    void given_three_activated_versions_when_deleting_old_versions_then_the_oldest_is_deleted_with_its_addresses() {
        long first = activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        long second = activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        long third = activeVersionWith(BERLIN_ADDRESSES, threeAddresses());

        int deleted = store.deleteOldVersions(BERLIN_ADDRESSES);

        assertThat(deleted).isEqualTo(1);
        assertThat(versionIdsOf(BERLIN_ADDRESSES)).containsExactly(second, third);
        assertThat(addressCountOf(first))
                .as("addresses of the deleted version (ON DELETE CASCADE)")
                .isZero();
        assertThat(addressCountOf(second)).isEqualTo(3);
        assertThat(addressCountOf(third)).isEqualTo(3);
    }

    @Test
    void given_an_orphaned_importing_version_when_deleting_old_versions_then_it_is_deleted_with_its_addresses() {
        long active = activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        long orphan = store.beginVersion(metadataOf(BERLIN_ADDRESSES));
        store.storeAddresses(orphan, threeAddresses());

        int deleted = store.deleteOldVersions(BERLIN_ADDRESSES);

        assertThat(deleted).isEqualTo(1);
        assertThat(versionIdsOf(BERLIN_ADDRESSES)).containsExactly(active);
        assertThat(addressCountOf(orphan)).isZero();
    }

    @Test
    void given_old_versions_of_another_source_when_deleting_old_versions_then_they_are_untouched() {
        long hamburgFirst = activeVersionWith(HAMBURG_ADDRESSES, threeAddresses());
        long hamburgSecond = activeVersionWith(HAMBURG_ADDRESSES, threeAddresses());
        long hamburgThird = activeVersionWith(HAMBURG_ADDRESSES, threeAddresses());
        long hamburgOrphan = store.beginVersion(metadataOf(HAMBURG_ADDRESSES));
        activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        activeVersionWith(BERLIN_ADDRESSES, threeAddresses());
        activeVersionWith(BERLIN_ADDRESSES, threeAddresses());

        store.deleteOldVersions(BERLIN_ADDRESSES);

        assertThat(versionIdsOf(HAMBURG_ADDRESSES))
                .containsExactly(hamburgFirst, hamburgSecond, hamburgThird, hamburgOrphan);
        assertThat(addressCountOf(hamburgFirst)).isEqualTo(3);
    }

    // --- lock per source (shared with the heat supply import, #51) ---

    @Test
    void given_a_source_locked_by_one_store_when_another_store_tries_to_lock_it_then_the_lock_is_not_granted() {
        AddressStore otherProcess = newStore();

        try (SourceLock lock = store.tryLock(BERLIN_ADDRESSES).orElseThrow()) {
            assertThat(otherProcess.tryLock(BERLIN_ADDRESSES)).isEmpty();
        }
        Optional<SourceLock> again = otherProcess.tryLock(BERLIN_ADDRESSES);
        assertThat(again).as("lock after release").isPresent();
        again.orElseThrow().close();
    }

    // --- #69 criterion 2: the pg_trgm index serves a type-ahead search ---

    @Test
    void
            given_hauptstrasse_1_among_other_addresses_when_searching_hauptstr_1_by_trigram_similarity_then_it_ranks_first() {
        activeVersionWith(
                BERLIN_ADDRESSES,
                List.of(
                        address("1", "Hauptstraße", 1, "10827", "Schöneberg"),
                        address("2", "Hauptstraße", 112, "10827", "Schöneberg"),
                        address("3", "Hauptweg", 12, "12105", "Mariendorf"),
                        rathausstrasse15()));

        List<String> found = jdbc.sql("""
                        SELECT a.street || ' ' || a.house_number
                        FROM address a JOIN data_version v ON v.id = a.data_version_id
                        WHERE v.source_id = ? AND v.status = 'ACTIVE' AND a.search_text % ?
                        ORDER BY similarity(a.search_text, ?) DESC, a.source_key
                        """)
                .param(BERLIN_ADDRESSES.sourceId())
                .param("hauptstr 1")
                .param("hauptstr 1")
                .query(String.class)
                .list();

        assertThat(found).isNotEmpty().first().isEqualTo("Hauptstraße 1");
        assertThat(found).doesNotContain("Rathausstraße 15");
    }

    @Test
    void given_many_addresses_when_planning_a_trigram_search_then_the_trigram_index_on_the_search_text_is_used()
            throws SQLException {
        activeVersionWith(BERLIN_ADDRESSES, manyAddresses(2_000));
        jdbc.sql("ANALYZE address").update();

        String plan = explainWithoutSequentialScans("SELECT id FROM address WHERE search_text % 'hauptstr 1'");

        assertThat(plan).doesNotContain("Seq Scan").containsPattern("Index Scan|Bitmap Index Scan");
        assertThat(indexNameIn(plan))
                .satisfies(index -> assertThat(indexDefinition(index))
                        .contains("gin")
                        .contains("search_text")
                        .contains("gin_trgm_ops"));
    }

    // --- Q-023: postcodes of the active version only (the index itself is checked by the changelog test) ---

    @Test
    void
            given_an_active_and_a_superseded_version_when_querying_the_postcodes_of_the_active_one_then_only_its_are_found() {
        activeVersionWith(BERLIN_ADDRESSES, List.of(address("1", "Alte Straße", 1, "13587", "Hakenfelde")));
        long active = activeVersionWith(BERLIN_ADDRESSES, List.of(rathausstrasse15(), werderstrasse20()));
        long importing = store.beginVersion(metadataOf(BERLIN_ADDRESSES));
        store.storeAddresses(importing, List.of(address("9", "Neue Straße", 1, "15569", "Rahnsdorf")));
        String postcodeQuery = """
                SELECT DISTINCT a.postcode FROM address a JOIN data_version v ON v.id = a.data_version_id
                WHERE v.source_id = 'DS-BER-02' AND v.status = 'ACTIVE' ORDER BY 1
                """;

        assertThat(jdbc.sql(postcodeQuery).query(String.class).list()).containsExactly("10178", "13587");
        assertThat(addressCountOf(active)).isEqualTo(2);
    }

    // --- helpers ---

    private static AddressStore newStore() {
        return new JdbcAddressStore(jdbc, transactionTemplate, dataSource);
    }

    private long activeVersionWith(DataSetKey key, List<ImportedAddress> addresses) {
        long versionId = store.beginVersion(metadataOf(key));
        store.storeAddresses(versionId, addresses);
        store.activate(versionId);
        return versionId;
    }

    private static DataVersionMetadata metadataOf(DataSetKey key) {
        return new DataVersionMetadata(
                new SourceDescription(key.sourceId(), key.dataSet(), ZERO_LICENSE, Optional.empty()),
                new DataDate(IMPORT_DATE, DataDateKind.IMPORT_DATE));
    }

    private static String statusOf(long versionId) {
        return jdbc.sql("SELECT status FROM data_version WHERE id = ?")
                .param(versionId)
                .query(String.class)
                .single();
    }

    private static long addressCountOf(long versionId) {
        return jdbc.sql("SELECT count(*) FROM address WHERE data_version_id = ?")
                .param(versionId)
                .query(Long.class)
                .single();
    }

    private static List<Long> versionIdsOf(DataSetKey key) {
        return jdbc.sql("SELECT id FROM data_version WHERE source_id = ? ORDER BY id")
                .param(key.sourceId())
                .query(Long.class)
                .list();
    }

    private static String searchTextOf(String sourceKey) {
        return jdbc.sql("SELECT search_text FROM address WHERE source_key = ?")
                .param(sourceKey)
                .query(String.class)
                .single();
    }

    /** EXPLAIN of the query in one session with sequential scans disabled, so any usable index is chosen. */
    private static String explainWithoutSequentialScans(String query) throws SQLException {
        try (Connection connection = DriverManager.getConnection(
                        POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
                Statement statement = connection.createStatement()) {
            statement.execute("SET enable_seqscan = off");
            List<String> lines = new ArrayList<>();
            try (ResultSet plan = statement.executeQuery("EXPLAIN " + query)) {
                while (plan.next()) {
                    lines.add(plan.getString(1));
                }
            }
            return String.join("\n", lines);
        }
    }

    /** The index named in an EXPLAIN line such as {@code Bitmap Index Scan on address_search_text_idx}. */
    private static String indexNameIn(String plan) {
        Matcher matcher = INDEX_IN_PLAN.matcher(plan);
        assertThat(matcher.find()).as("plan names an index: %s", plan).isTrue();
        return matcher.group(1);
    }

    private static String indexDefinition(String indexName) {
        return jdbc.sql("SELECT indexdef FROM pg_indexes WHERE indexname = ?")
                .param(indexName)
                .query(String.class)
                .single();
    }

    private static List<ImportedAddress> threeAddresses() {
        return List.of(werderstrasse20(), werderstrasse20a(), rathausstrasse15());
    }

    private static List<ImportedAddress> manyAddresses(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(number ->
                        address(String.valueOf(number), "Teststraße " + (number % 97), number, "10115", "Mitte"))
                .collect(Collectors.toList());
    }

    private static ImportedAddress werderstrasse20() {
        return imported(
                new Address(
                        City.BERLIN,
                        "0000000001",
                        "Werderstraße",
                        20,
                        Optional.empty(),
                        "13587",
                        "Hakenfelde",
                        "Spandau"),
                378832.089,
                5825529.649);
    }

    private static ImportedAddress werderstrasse20a() {
        return imported(
                new Address(
                        City.BERLIN,
                        "0000000002",
                        "Werderstraße",
                        20,
                        Optional.of("A"),
                        "13587",
                        "Hakenfelde",
                        "Spandau"),
                378838.4,
                5825530.229);
    }

    private static ImportedAddress rathausstrasse15() {
        return imported(
                new Address(
                        City.BERLIN, "0000144008", "Rathausstraße", 15, Optional.empty(), "10178", "Mitte", "Mitte"),
                RATHAUSSTRASSE_15_EASTING,
                RATHAUSSTRASSE_15_NORTHING);
    }

    private static ImportedAddress address(
            String sourceKey, String street, int houseNumber, String postcode, String district) {
        return imported(
                new Address(City.BERLIN, sourceKey, street, houseNumber, Optional.empty(), postcode, district, "Mitte"),
                RATHAUSSTRASSE_15_EASTING + houseNumber,
                RATHAUSSTRASSE_15_NORTHING);
    }

    private static ImportedAddress rathausmarkt1() {
        return imported(
                new Address(
                        City.HAMBURG,
                        KEY_RATHAUSMARKT_1,
                        "Rathausmarkt",
                        1,
                        Optional.empty(),
                        "20095",
                        "Hamburg-Altstadt",
                        "Hamburg-Mitte"),
                RATHAUSMARKT_1_EASTING,
                RATHAUSMARKT_1_NORTHING,
                HAMBURG_SOURCE_SRID);
    }

    private static ImportedAddress hamburgAddress(String sourceKey, int houseNumber) {
        return imported(
                new Address(
                        City.HAMBURG,
                        sourceKey,
                        "Rathausmarkt",
                        houseNumber,
                        Optional.empty(),
                        "20095",
                        "Hamburg-Altstadt",
                        "Hamburg-Mitte"),
                RATHAUSMARKT_1_EASTING + houseNumber,
                RATHAUSMARKT_1_NORTHING,
                HAMBURG_SOURCE_SRID);
    }

    private static ImportedAddress imported(Address address, double easting, double northing) {
        return imported(address, easting, northing, SOURCE_SRID);
    }

    private static ImportedAddress imported(Address address, double easting, double northing, int srid) {
        byte[] wkb = new WKBWriter(2).write(new GeometryFactory().createPoint(new Coordinate(easting, northing)));
        return new ImportedAddress(address, new AreaGeometry(wkb, srid));
    }
}
