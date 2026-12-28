package de.myheatplan.app.api.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import javax.sql.DataSource;
import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.command.core.UpdateCountCommandStep;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.Test;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Migration of existing data versions to the data set of #119 (criterion 1, ADR-0010, ADR-0015): a database migrated
 * up to changeset 0007 is updated to changeset 0008. Every version gets the data set of its import and keeps
 * everything else; a version of an unknown source makes the migration fail without changing anything. Runs Liquibase
 * directly without Spring, so the API does not migrate the database to the latest changeset at startup.
 */
@Testcontainers
class DataVersionDataSetMigrationTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final List<String> CHANGE_SETS_BEFORE_DATA_SET = List.of(
            "0001-postgis-extension",
            "0002-data-version",
            "0003-heat-supply-area",
            "0004-supply-statement",
            "0005-data-version-source-metadata",
            "0006-address",
            "0007-heat-supply-area-geography-index");

    private static final Map<String, String> DATA_SET_BY_SOURCE = Map.of(
            "DS-BER-01", "HEAT_SUPPLY_AREAS",
            "DS-HH-04", "HEAT_SUPPLY_AREAS",
            "DS-BER-02", "ADDRESSES",
            "DS-HH-05", "ADDRESSES");
    private static final List<String> STATUSES = List.of("SUPERSEDED", "FAILED", "ACTIVE", "IMPORTING");

    /** A documented source that was never imported, so no data set is known for it. */
    private static final String SOURCE_WITHOUT_DATA_SET = "DS-HH-01";

    private static final OffsetDateTime FIRST_CREATED_AT = OffsetDateTime.parse("2026-12-01T08:00:00Z");
    private static final String NOT_NULL_VIOLATION = "23502";

    /** Every column of a version before 0008 as one text per version, ordered by id. */
    private static final String ORIGINAL_COLUMNS = """
            SELECT concat_ws('|', id, source_id, status, created_at, coalesce(activated_at::text, 'never'),
                             license_id, license_name, license_url, coalesce(attribution_text, 'none'),
                             data_date, data_date_kind)
            FROM data_version ORDER BY id
            """;

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Test
    void givenVersionsOfAllSourcesInAllStatusesBefore0008_whenMigrated_thenEveryVersionHasItsDataSetAndIsOtherwiseKept()
            throws Exception {
        DataSource dataSource = databaseBeforeDataSet("all_sources");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        insertVersionsOfAllSourcesInAllStatuses(jdbc);
        List<String> before = jdbc.queryForList(ORIGINAL_COLUMNS, String.class);
        assertThat(before).hasSize(DATA_SET_BY_SOURCE.size() * STATUSES.size());

        updateToDataSet(dataSource);

        assertThat(jdbc.queryForList(ORIGINAL_COLUMNS, String.class)).isEqualTo(before);
        DATA_SET_BY_SOURCE.forEach((sourceId, dataSet) -> assertThat(jdbc.queryForList(
                        "SELECT data_set FROM data_version WHERE source_id = ?", String.class, sourceId))
                .as("data sets of the versions of %s", sourceId)
                .hasSize(STATUSES.size())
                .containsOnly(dataSet));
    }

    @Test
    void givenAVersionOfAnUnknownSourceBefore0008_whenMigrated_thenTheMigrationFailsAndTheDataIsUnchanged()
            throws Exception {
        DataSource dataSource = databaseBeforeDataSet("unknown_source");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        insertVersionsOfAllSourcesInAllStatuses(jdbc);
        insertDataVersion(jdbc, SOURCE_WITHOUT_DATA_SET, "ACTIVE", FIRST_CREATED_AT);
        List<String> before = jdbc.queryForList(ORIGINAL_COLUMNS, String.class);

        Throwable failure = catchThrowable(() -> updateToDataSet(dataSource));

        assertThat(failure).as("failure of the migration").isNotNull();
        assertThat(NestedExceptionUtils.getMostSpecificCause(failure))
                .isInstanceOfSatisfying(
                        SQLException.class,
                        cause -> assertThat(cause.getSQLState())
                                .as("SQL state of: %s", cause.getMessage())
                                .isEqualTo(NOT_NULL_VIOLATION));
        assertThat(jdbc.queryForList(ORIGINAL_COLUMNS, String.class)).isEqualTo(before);
        assertThat(new SchemaInspector(jdbc).columns("data_version"))
                .extracting(SchemaInspector.Column::name)
                .doesNotContain("data_set");
        assertThat(appliedChangeSetIds(jdbc)).isEqualTo(CHANGE_SETS_BEFORE_DATA_SET);
    }

    /** Creates an own database in the container, migrated up to changeset 0007. */
    private static DataSource databaseBeforeDataSet(String name) throws Exception {
        new JdbcTemplate(dataSourceOf(POSTGIS.getJdbcUrl())).execute("CREATE DATABASE " + name);
        DataSource dataSource = dataSourceOf(POSTGIS.getJdbcUrl().replace("/" + POSTGIS.getDatabaseName(), "/" + name));
        runLiquibase(
                dataSource,
                new CommandScope(UpdateCountCommandStep.COMMAND_NAME)
                        .addArgumentValue(UpdateCountCommandStep.COUNT_ARG, CHANGE_SETS_BEFORE_DATA_SET.size()));
        assertThat(appliedChangeSetIds(new JdbcTemplate(dataSource)))
                .as("changesets applied before the data was inserted")
                .isEqualTo(CHANGE_SETS_BEFORE_DATA_SET);
        return dataSource;
    }

    private static DataSource dataSourceOf(String url) {
        return new DriverManagerDataSource(url, POSTGIS.getUsername(), POSTGIS.getPassword());
    }

    private static List<String> appliedChangeSetIds(JdbcTemplate jdbc) {
        return jdbc.queryForList(
                "SELECT id FROM " + SchemaInspector.CHANGELOG_TABLE + " ORDER BY orderexecuted", String.class);
    }

    private static void insertVersionsOfAllSourcesInAllStatuses(JdbcTemplate jdbc) {
        OffsetDateTime createdAt = FIRST_CREATED_AT;
        for (String sourceId : new TreeSet<>(DATA_SET_BY_SOURCE.keySet())) {
            for (String status : STATUSES) {
                insertDataVersion(jdbc, sourceId, status, createdAt);
                createdAt = createdAt.plusHours(1);
            }
        }
    }

    private static void insertDataVersion(JdbcTemplate jdbc, String sourceId, String status, OffsetDateTime createdAt) {
        boolean wasActivated = List.of("ACTIVE", "SUPERSEDED").contains(status);
        jdbc.update("""
                INSERT INTO data_version (source_id, status, created_at, activated_at, license_id, license_name,
                                          license_url, data_date, data_date_kind)
                VALUES (?, ?, ?, ?, 'dl-de/zero-2-0', 'Datenlizenz Deutschland – Zero – Version 2.0',
                        'https://www.govdata.de/dl-de/zero-2-0', DATE '2026-12-01', 'IMPORT_DATE')
                """, sourceId, status, createdAt, wasActivated ? createdAt.plusMinutes(10) : null);
    }

    /** Applies only changeset 0008, because later changesets may change the versions as well (#130). */
    private static void updateToDataSet(DataSource dataSource) throws Exception {
        runLiquibase(
                dataSource,
                new CommandScope(UpdateCountCommandStep.COMMAND_NAME)
                        .addArgumentValue(UpdateCountCommandStep.COUNT_ARG, 1));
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
}
