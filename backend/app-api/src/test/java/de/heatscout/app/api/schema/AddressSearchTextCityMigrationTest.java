package de.heatscout.app.api.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.heatscout.adapters.shared.postgis.PostgisContainers;
import de.heatscout.domain.shared.address.Address;
import de.heatscout.domain.shared.address.AddressSearchText;
import de.heatscout.domain.shared.heatsupply.City;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.command.core.RollbackCountCommandStep;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.UpdateCountCommandStep;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Data migration {@code 0008-address-search-text-city.sql} (#71, decision 4 as amended, ADR-0010): a database
 * migrated up to changeset 0007 with a Berlin and a Hamburg address whose search text was written without the city
 * is updated to the current changelog; the normalised city name is appended, so the stored text equals
 * {@link AddressSearchText#of(Address)} and no re-import is needed. The rollback removes the suffix again. Runs
 * Liquibase directly without Spring, so the API does not migrate the database to the latest changeset at startup.
 */
@Testcontainers
class AddressSearchTextCityMigrationTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final List<String> CHANGE_SETS_BEFORE_CITY_IN_SEARCH_TEXT = List.of(
            "0001-postgis-extension",
            "0002-data-version",
            "0003-heat-supply-area",
            "0004-supply-statement",
            "0005-data-version-source-metadata",
            "0006-address",
            "0007-heat-supply-area-geography-index");
    private static final String CITY_IN_SEARCH_TEXT_CHANGE_SET = "0008-address-search-text-city";

    private static final Address RATHAUSSTRASSE_15 =
            new Address(City.BERLIN, "0000144008", "Rathausstraße", 15, Optional.empty(), "10178", "Mitte", "Mitte");
    /** Search text of Rathausstraße 15 as #69 wrote it, without the city. */
    private static final String RATHAUSSTRASSE_15_TEXT_BEFORE = "rathausstr 15 10178 mitte";

    private static final Address RATHAUSMARKT_1 = new Address(
            City.HAMBURG,
            "02;1;01;102;0102;R0530;1",
            "Rathausmarkt",
            1,
            Optional.empty(),
            "20095",
            "Hamburg-Altstadt",
            "Hamburg-Mitte");
    /** Search text of Rathausmarkt 1 as #70 wrote it; the district already contains the word "hamburg". */
    private static final String RATHAUSMARKT_1_TEXT_BEFORE = "rathausmarkt 1 20095 hamburg altstadt";

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static JdbcTemplate jdbc;

    @BeforeAll
    static void migrateUpToChangeSet0007InsertAddressesAndUpdateToTheLatestChangeSet() throws Exception {
        DataSource dataSource =
                new DriverManagerDataSource(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
        jdbc = new JdbcTemplate(dataSource);

        runLiquibase(new CommandScope(UpdateCountCommandStep.COMMAND_NAME)
                .addArgumentValue(UpdateCountCommandStep.COUNT_ARG, CHANGE_SETS_BEFORE_CITY_IN_SEARCH_TEXT.size()));
        assertThat(jdbc.queryForList(
                        "SELECT id FROM " + SchemaInspector.CHANGELOG_TABLE + " ORDER BY orderexecuted", String.class))
                .as("changesets applied before the addresses were inserted")
                .isEqualTo(CHANGE_SETS_BEFORE_CITY_IN_SEARCH_TEXT);

        insertAddress(insertDataVersion("DS-BER-02"), RATHAUSSTRASSE_15, RATHAUSSTRASSE_15_TEXT_BEFORE, 13.409, 52.518);
        insertAddress(insertDataVersion("DS-HH-05"), RATHAUSMARKT_1, RATHAUSMARKT_1_TEXT_BEFORE, 9.993, 53.551);

        runLiquibase(new CommandScope(UpdateCommandStep.COMMAND_NAME));
    }

    @Test
    void givenDatabaseAt0007_whenUpdated_thenTheCityChangeSetIsApplied() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE + " WHERE id = ?",
                Integer.class,
                CITY_IN_SEARCH_TEXT_CHANGE_SET);

        assertThat(applied).isEqualTo(1);
    }

    @Test
    void givenAddressesStoredWithoutCity_whenMigrated_thenTheirSearchTextEqualsAddressSearchTextOf() {
        assertThat(searchTexts())
                .containsExactly(
                        tuple(RATHAUSSTRASSE_15.sourceKey(), AddressSearchText.of(RATHAUSSTRASSE_15)),
                        tuple(RATHAUSMARKT_1.sourceKey(), AddressSearchText.of(RATHAUSMARKT_1)));
        assertThat(searchTexts())
                .containsExactly(
                        tuple(RATHAUSSTRASSE_15.sourceKey(), "rathausstr 15 10178 mitte berlin"),
                        tuple(RATHAUSMARKT_1.sourceKey(), "rathausmarkt 1 20095 hamburg altstadt hamburg"));
    }

    @Test
    void givenMigratedAddresses_whenRollingBackTheCityChangeSet_thenTheCityIsRemovedAndUpdatingAppendsItAgain()
            throws Exception {
        int changeSetsAfter0007 = changeSetsAfter(CHANGE_SETS_BEFORE_CITY_IN_SEARCH_TEXT.getLast());

        runLiquibase(new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
                .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, changeSetsAfter0007));

        assertThat(searchTexts())
                .as("search texts after the rollback")
                .containsExactly(
                        tuple(RATHAUSSTRASSE_15.sourceKey(), RATHAUSSTRASSE_15_TEXT_BEFORE),
                        tuple(RATHAUSMARKT_1.sourceKey(), RATHAUSMARKT_1_TEXT_BEFORE));

        runLiquibase(new CommandScope(UpdateCommandStep.COMMAND_NAME));

        assertThat(searchTexts())
                .as("search texts after updating again")
                .containsExactly(
                        tuple(RATHAUSSTRASSE_15.sourceKey(), AddressSearchText.of(RATHAUSSTRASSE_15)),
                        tuple(RATHAUSMARKT_1.sourceKey(), AddressSearchText.of(RATHAUSMARKT_1)));
    }

    private static List<Tuple> searchTexts() {
        return jdbc.query(
                "SELECT source_key, search_text FROM address ORDER BY id",
                (rs, rowNum) -> tuple(rs.getString(1), rs.getString(2)));
    }

    /** Number of changesets applied after the given one, i.e. 0008 and any later changeset. */
    private static int changeSetsAfter(String changeSetId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE orderexecuted > (SELECT orderexecuted FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE id = ?)",
                Integer.class,
                changeSetId);
        assertThat(count).as("changesets after %s", changeSetId).isPositive();
        return count;
    }

    private static long insertDataVersion(String sourceId) {
        return jdbc.queryForObject("""
                INSERT INTO data_version (source_id, status, activated_at, license_id, license_name, license_url,
                                          data_date, data_date_kind)
                VALUES (?, 'ACTIVE', now(), 'dl-de/zero-2-0', 'Datenlizenz Deutschland – Zero – Version 2.0',
                        'https://www.govdata.de/dl-de/zero-2-0', DATE '2026-12-20', 'IMPORT_DATE')
                RETURNING id
                """, Long.class, sourceId);
    }

    private static void insertAddress(
            long versionId, Address address, String searchText, double longitude, double latitude) {
        jdbc.update(
                """
                INSERT INTO address (data_version_id, city, source_key, street, house_number, house_number_suffix,
                                     postcode, district, borough, search_text, geom)
                VALUES (?, ?, ?, ?, ?, NULL, ?, ?, ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326))
                """,
                versionId,
                address.city().name(),
                address.sourceKey(),
                address.street(),
                address.houseNumber(),
                address.postcode(),
                address.district(),
                address.borough(),
                searchText,
                longitude,
                latitude);
    }

    private static void runLiquibase(CommandScope command) throws Exception {
        try (Connection connection = connect();
                Database database = DatabaseFactory.getInstance()
                        .findCorrectDatabaseImplementation(new JdbcConnection(connection))) {
            Scope.child(
                    Map.of(Scope.Attr.resourceAccessor.name(), new ClassLoaderResourceAccessor()),
                    () -> command.addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
                            .addArgumentValue(DatabaseChangelogCommandStep.CHANGELOG_FILE_ARG, MASTER_CHANGELOG)
                            .execute());
        }
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
    }
}
