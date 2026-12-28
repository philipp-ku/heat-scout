package de.myheatplan.app.api.schema;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.app.api.ApiApplication;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.command.core.RollbackCountCommandStep;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Rollback of the heat supply schema (#23, #52, ADR-0010): every changeset has a working {@code
 * --rollback}, so rolling back all changesets and updating again succeeds; rolling back the source
 * metadata changeset (0005) drops its columns again, and rolling back the geography index changeset (0007, #72)
 * drops the index again; rolling back the data set changeset (0008, #119) drops the column and restores the unique
 * index per source.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "myheatplan.public-base-url=https://myheatplan.example")
class HeatSupplySchemaRollbackTest {

    /** Master changelog of the module {@code adapters}, as agreed in the plan of #23. */
    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";

    /** Changeset that precedes the source metadata of the data version (#52). */
    private static final String LAST_CHANGE_SET_BEFORE_SOURCE_METADATA = "0004-supply-statement";

    private static final List<String> SOURCE_METADATA_COLUMNS =
            List.of("license_id", "license_name", "license_url", "attribution_text", "data_date", "data_date_kind");

    /** Changeset that precedes the geography index of the heat supply areas (#72). */
    private static final String LAST_CHANGE_SET_BEFORE_GEOGRAPHY_INDEX = "0006-address";

    private static final String GEOGRAPHY_INDEX = "heat_supply_area_geog_idx";

    /** Changeset that precedes the data set of the data version (#119). */
    private static final String LAST_CHANGE_SET_BEFORE_DATA_SET = "0007-heat-supply-area-geography-index";

    private static final String DATA_SET_COLUMN = "data_set";
    private static final String ACTIVE_SOURCE_INDEX = "data_version_active_source_uk";
    private static final String ACTIVE_DATA_SET_INDEX = "data_version_active_data_set_uk";

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void givenMigratedDatabase_whenRollingBackAllChangeSetsAndUpdatingAgain_thenTheSchemaIsRestored() throws Exception {
        SchemaInspector schema = new SchemaInspector(jdbc);
        int appliedChangeSets = schema.appliedChangeSetCount();
        assertThat(appliedChangeSets).isPositive();

        rollback(appliedChangeSets);

        assertThat(schema.appliedChangeSetCount()).isZero();
        assertThat(SchemaInspector.HEAT_SUPPLY_TABLES).noneMatch(schema::tableExists);

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(SchemaInspector.HEAT_SUPPLY_TABLES).allMatch(schema::tableExists);
    }

    @Test
    void
            givenMigratedDatabase_whenRollingBackTheSourceMetadataChangeSet_thenItsColumnsAreDroppedAndUpdatingAddsThemAgain()
                    throws Exception {
        SchemaInspector schema = new SchemaInspector(jdbc);
        int appliedChangeSets = schema.appliedChangeSetCount();
        assertThat(columnNamesOfDataVersion()).containsAll(SOURCE_METADATA_COLUMNS);

        rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_SOURCE_METADATA));

        assertThat(schema.tableExists("data_version")).isTrue();
        assertThat(columnNamesOfDataVersion())
                .doesNotContainAnyElementsOf(SOURCE_METADATA_COLUMNS)
                .containsExactlyInAnyOrder("id", "source_id", "status", "created_at", "activated_at");

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(columnNamesOfDataVersion()).containsAll(SOURCE_METADATA_COLUMNS);
    }

    @Test
    void givenMigratedDatabase_whenRollingBackTheGeographyIndexChangeSet_thenTheIndexIsDroppedAndUpdatingAddsItAgain()
            throws Exception {
        SchemaInspector schema = new SchemaInspector(jdbc);
        int appliedChangeSets = schema.appliedChangeSetCount();
        assertThat(hasGeographyIndex(schema)).as("index before the rollback").isTrue();

        rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_GEOGRAPHY_INDEX));

        assertThat(schema.tableExists("heat_supply_area")).isTrue();
        assertThat(hasGeographyIndex(schema)).as("index after the rollback").isFalse();

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(hasGeographyIndex(schema)).as("index after the update").isTrue();
    }

    @Test
    void givenMigratedDatabase_whenRollingBackTheDataSetChangeSet_thenColumnsAndIndexAreRestoredAndUpdatingWorksAgain()
            throws Exception {
        SchemaInspector schema = new SchemaInspector(jdbc);
        int appliedChangeSets = schema.appliedChangeSetCount();
        assertThat(columnNamesOfDataVersion()).as("columns before the rollback").contains(DATA_SET_COLUMN);

        rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_DATA_SET));

        assertThat(columnNamesOfDataVersion())
                .containsAll(SOURCE_METADATA_COLUMNS)
                .contains("id", "source_id", "status", "created_at", "activated_at")
                .hasSize(SOURCE_METADATA_COLUMNS.size() + 5);
        assertThat(schema.indexDefinitions("data_version"))
                .as("indexes after the rollback")
                .anyMatch(definition -> definition.matches(
                        "CREATE UNIQUE INDEX " + ACTIVE_SOURCE_INDEX + " .*\\(source_id\\) WHERE .*'ACTIVE'.*"))
                .noneMatch(definition -> definition.contains(ACTIVE_DATA_SET_INDEX));

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(columnNamesOfDataVersion()).contains(DATA_SET_COLUMN);
        assertThat(schema.indexDefinitions("data_version"))
                .as("indexes after the update")
                .anyMatch(definition -> definition.contains(ACTIVE_DATA_SET_INDEX))
                .noneMatch(definition -> definition.contains(ACTIVE_SOURCE_INDEX));
    }

    private static boolean hasGeographyIndex(SchemaInspector schema) {
        return schema.indexDefinitions("heat_supply_area").stream()
                .anyMatch(definition -> definition.contains(GEOGRAPHY_INDEX));
    }

    private List<String> columnNamesOfDataVersion() {
        return new SchemaInspector(jdbc)
                .columns("data_version").stream()
                        .map(SchemaInspector.Column::name)
                        .toList();
    }

    /** Number of changesets applied after the given one, e.g. 0005 and any later changeset after 0004. */
    private int changeSetsAfter(String changeSetId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE orderexecuted > (SELECT orderexecuted FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE id = ?)",
                Integer.class,
                changeSetId);
        assertThat(count).as("changesets after %s", changeSetId).isPositive();
        return count;
    }

    private void rollback(int changeSetCount) throws Exception {
        runLiquibase(new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
                .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, changeSetCount));
    }

    private void update() throws Exception {
        runLiquibase(new CommandScope(UpdateCommandStep.COMMAND_NAME));
    }

    private void runLiquibase(CommandScope command) throws Exception {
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
