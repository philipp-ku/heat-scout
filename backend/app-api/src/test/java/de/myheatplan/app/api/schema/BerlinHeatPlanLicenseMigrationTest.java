package de.myheatplan.app.api.schema;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import java.sql.Connection;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.command.core.RollbackCountCommandStep;
import liquibase.command.core.UpdateCountCommandStep;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Correction of the license of existing Berlin heat plan versions (#130 criteria 3 and 5, ADR-0010): in a database
 * migrated up to changeset 0012, changeset 0013 gives every version of DS-BER-01 the license and the attribution that
 * the provider states, and changes nothing else; its rollback restores the old values. Runs Liquibase directly without
 * Spring, so the API does not migrate the database to the latest changeset at startup.
 */
@Testcontainers
class BerlinHeatPlanLicenseMigrationTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final int CHANGE_SETS_BEFORE_LICENSE = 12;
    private static final String LAST_CHANGE_SET_BEFORE_LICENSE = "0012-address-geography-index";
    private static final String LICENSE_CHANGE_SET = "0013-berlin-heat-plan-license";

    private static final String BERLIN_HEAT_PLAN = "DS-BER-01";
    private static final List<String> STATUSES = List.of("SUPERSEDED", "FAILED", "ACTIVE", "IMPORTING");
    private static final OffsetDateTime FIRST_CREATED_AT = OffsetDateTime.parse("2026-12-01T08:00:00Z");

    private static final LicenseColumns ZERO = new LicenseColumns(
            "dl-de/zero-2-0",
            "Datenlizenz Deutschland – Zero – Version 2.0",
            "https://www.govdata.de/dl-de/zero-2-0",
            null);
    private static final LicenseColumns HAMBURG = new LicenseColumns(
            "dl-de/by-2-0",
            "Datenlizenz Deutschland – Namensnennung – Version 2.0",
            "https://www.govdata.de/dl-de/by-2-0",
            "Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft");
    /** The values that docs/data-sources.md states; the applied changeset must never change, so they are fixed here. */
    private static final LicenseColumns BERLIN_CC_BY = new LicenseColumns(
            "cc-by/4.0",
            "Creative Commons Namensnennung 4.0 International Public License",
            "https://creativecommons.org/licenses/by/4.0/legalcode.de",
            "Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz,"
                    + " restliche Daten: Geoportal / Wärmeplanung");

    private static final List<ImportedDataSet> DATA_SETS = List.of(
            new ImportedDataSet(BERLIN_HEAT_PLAN, "HEAT_SUPPLY_AREAS", ZERO),
            new ImportedDataSet(BERLIN_HEAT_PLAN, "BUILDINGS", ZERO),
            new ImportedDataSet("DS-BER-02", "ADDRESSES", ZERO),
            new ImportedDataSet("DS-HH-04", "HEAT_SUPPLY_AREAS", HAMBURG));

    private static final String ALL_COLUMNS = "SELECT to_jsonb(v)::text FROM data_version v ORDER BY id";
    private static final String COLUMNS_OF_OTHER_SOURCES =
            "SELECT to_jsonb(v)::text FROM data_version v WHERE source_id <> 'DS-BER-01' ORDER BY id";
    private static final String COLUMNS_WITHOUT_LICENSE = """
            SELECT (to_jsonb(v) - 'license_id' - 'license_name' - 'license_url' - 'attribution_text')::text
            FROM data_version v ORDER BY id
            """;

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Test
    void givenVersionsOfAllStatusesBefore0013_whenMigrated_thenOnlyTheLicenseOfTheBerlinHeatPlanIsCorrected()
            throws Exception {
        DataSource dataSource = databaseBeforeLicense("license_update");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<String> otherSources = jdbc.queryForList(COLUMNS_OF_OTHER_SOURCES, String.class);
        List<String> withoutLicense = jdbc.queryForList(COLUMNS_WITHOUT_LICENSE, String.class);

        updateByOneChangeSet(dataSource);

        assertThat(licensesOfTheBerlinHeatPlan(jdbc))
                .as("licenses of both data sets in all statuses")
                .hasSize(2 * STATUSES.size())
                .containsOnly(BERLIN_CC_BY);
        assertThat(jdbc.queryForList(COLUMNS_OF_OTHER_SOURCES, String.class))
                .as("versions of the other sources")
                .hasSize(2 * STATUSES.size())
                .isEqualTo(otherSources);
        assertThat(jdbc.queryForList(COLUMNS_WITHOUT_LICENSE, String.class))
                .as("columns other than license and attribution")
                .isEqualTo(withoutLicense);
    }

    @Test
    void givenCorrectedVersions_whenRolledBack_thenTheOldValuesAreRestoredAndUpdatingAgainCorrectsThem()
            throws Exception {
        DataSource dataSource = databaseBeforeLicense("license_rollback");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        List<String> before = jdbc.queryForList(ALL_COLUMNS, String.class);
        updateByOneChangeSet(dataSource);
        assertThat(lastChangeSetId(jdbc)).as("applied changeset").isEqualTo(LICENSE_CHANGE_SET);

        runLiquibase(
                dataSource,
                new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
                        .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, 1));

        assertThat(lastChangeSetId(jdbc)).isEqualTo(LAST_CHANGE_SET_BEFORE_LICENSE);
        assertThat(jdbc.queryForList(ALL_COLUMNS, String.class))
                .as("versions after the rollback")
                .isEqualTo(before);

        updateByOneChangeSet(dataSource);

        assertThat(licensesOfTheBerlinHeatPlan(jdbc))
                .as("licenses after the second update")
                .containsOnly(BERLIN_CC_BY);
    }

    /** Creates an own database in the container, migrated up to changeset 0012, with versions of all data sets. */
    private static DataSource databaseBeforeLicense(String name) throws Exception {
        new JdbcTemplate(dataSourceOf(POSTGIS.getJdbcUrl())).execute("CREATE DATABASE " + name);
        DataSource dataSource = dataSourceOf(POSTGIS.getJdbcUrl().replace("/" + POSTGIS.getDatabaseName(), "/" + name));
        update(dataSource, CHANGE_SETS_BEFORE_LICENSE);
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        assertThat(lastChangeSetId(jdbc))
                .as("last changeset before the data was inserted")
                .isEqualTo(LAST_CHANGE_SET_BEFORE_LICENSE);
        insertVersionsInAllStatuses(jdbc);
        return dataSource;
    }

    private static DataSource dataSourceOf(String url) {
        return new DriverManagerDataSource(url, POSTGIS.getUsername(), POSTGIS.getPassword());
    }

    private static void insertVersionsInAllStatuses(JdbcTemplate jdbc) {
        OffsetDateTime createdAt = FIRST_CREATED_AT;
        for (ImportedDataSet dataSet : DATA_SETS) {
            for (String status : STATUSES) {
                insertDataVersion(jdbc, dataSet, status, createdAt);
                createdAt = createdAt.plusHours(1);
            }
        }
    }

    private static void insertDataVersion(
            JdbcTemplate jdbc, ImportedDataSet dataSet, String status, OffsetDateTime createdAt) {
        boolean wasActivated = List.of("ACTIVE", "SUPERSEDED").contains(status);
        LicenseColumns license = dataSet.license();
        jdbc.update(
                """
                INSERT INTO data_version (source_id, data_set, status, created_at, activated_at, license_id,
                                          license_name, license_url, attribution_text, data_date, data_date_kind)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, DATE '2026-12-01', 'IMPORT_DATE')
                """,
                dataSet.sourceId(),
                dataSet.name(),
                status,
                createdAt,
                wasActivated ? createdAt.plusMinutes(10) : null,
                license.id(),
                license.name(),
                license.url(),
                license.attributionText());
    }

    private static List<LicenseColumns> licensesOfTheBerlinHeatPlan(JdbcTemplate jdbc) {
        return jdbc.query(
                """
                SELECT license_id, license_name, license_url, attribution_text
                FROM data_version WHERE source_id = ? ORDER BY id
                """,
                (row, rowNumber) ->
                        new LicenseColumns(row.getString(1), row.getString(2), row.getString(3), row.getString(4)),
                BERLIN_HEAT_PLAN);
    }

    private static String lastChangeSetId(JdbcTemplate jdbc) {
        return jdbc.queryForObject(
                "SELECT id FROM " + SchemaInspector.CHANGELOG_TABLE + " ORDER BY orderexecuted DESC LIMIT 1",
                String.class);
    }

    /** Applies only the next changeset, so that later changesets do not affect this test. */
    private static void updateByOneChangeSet(DataSource dataSource) throws Exception {
        update(dataSource, 1);
    }

    private static void update(DataSource dataSource, int changeSetCount) throws Exception {
        runLiquibase(
                dataSource,
                new CommandScope(UpdateCountCommandStep.COMMAND_NAME)
                        .addArgumentValue(UpdateCountCommandStep.COUNT_ARG, changeSetCount));
    }

    private static void runLiquibase(DataSource dataSource, CommandScope command) throws Exception {
        try (Connection connection = dataSource.getConnection();
                Database database = DatabaseFactory.getInstance()
                        .findCorrectDatabaseImplementation(new JdbcConnection(connection))) {
            Scope.child(
                    Map.of(Scope.Attr.resourceAccessor.name(), new ClassLoaderResourceAccessor()),
                    () -> command.addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
                            .addArgumentValue(DatabaseChangelogCommandStep.CHANGELOG_FILE_ARG, MASTER_CHANGELOG)
                            .execute());
        }
    }

    /** The license columns of a data version; the attribution is null if the license requires none. */
    private record LicenseColumns(String id, String name, String url, String attributionText) {}

    /** A data set of a source as it was imported before changeset 0013. */
    private record ImportedDataSet(String sourceId, String name, LicenseColumns license) {}
}
