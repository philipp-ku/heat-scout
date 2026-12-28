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
import org.junit.jupiter.api.BeforeEach;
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
 * Liquibase changeset {@code 0011-building-check-area-spatial-indexes.sql} of the building check lookup (#104,
 * ADR-0015, ADR-0010): the indexes on the geometry and the geography of the areas, and the rollback with updating
 * again.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "myheatplan.public-base-url=https://myheatplan.example")
class BuildingCheckSpatialIndexSchemaTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String SPATIAL_INDEX_CHANGE_SET = "0011-building-check-area-spatial-indexes";
    private static final String LAST_CHANGE_SET_BEFORE_SPATIAL_INDEXES = "0010-building-age-and-type";
    private static final String AREA_TABLE = "building_check_area";
    private static final String GEOMETRY_INDEX = "building_check_area_geom_idx";
    private static final String GEOGRAPHY_INDEX = "building_check_area_geog_idx";

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    private SchemaInspector schema;

    @BeforeEach
    void createInspector() {
        schema = new SchemaInspector(jdbc);
    }

    @Test
    void givenEmptyDatabase_whenApiStarts_thenTheSpatialIndexChangeSetIsApplied() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE + " WHERE id = ?",
                Integer.class,
                SPATIAL_INDEX_CHANGE_SET);

        assertThat(applied).isEqualTo(1);
    }

    /** Areas that contain the location use this index. */
    @Test
    void givenMigratedSchema_whenInspectingIndexes_thenTheAreaGeometryHasAGistIndex() {
        assertThat(schema.indexDefinitions(AREA_TABLE))
                .anyMatch(definition -> definition.startsWith("CREATE INDEX " + GEOMETRY_INDEX + " ")
                        && definition.endsWith("USING gist (geom)"));
    }

    /** Metric distances with ST_DWithin on geography use this index. */
    @Test
    void givenMigratedSchema_whenInspectingIndexes_thenTheAreaGeometryHasAGistIndexOnItsGeography() {
        assertThat(schema.indexDefinitions(AREA_TABLE))
                .anyMatch(definition -> definition.startsWith("CREATE INDEX " + GEOGRAPHY_INDEX + " ")
                        && definition.endsWith("USING gist (((geom)::geography))"));
    }

    @Test
    void givenMigratedDatabase_whenRollingBackTheChangeSet_thenOnlyTheSpatialIndexesAreGoneAndUpdatingAddsThemAgain()
            throws Exception {
        int appliedChangeSets = schema.appliedChangeSetCount();
        List<String> indexesBefore = schema.indexDefinitions(AREA_TABLE);
        assertThat(indexesBefore)
                .as("indexes before the rollback")
                .anyMatch(definition -> definition.contains(GEOMETRY_INDEX))
                .anyMatch(definition -> definition.contains(GEOGRAPHY_INDEX));

        rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_SPATIAL_INDEXES));

        assertThat(schema.tableExists(AREA_TABLE)).isTrue();
        assertThat(schema.indexDefinitions(AREA_TABLE))
                .as("indexes after the rollback")
                .hasSize(indexesBefore.size() - 2)
                .noneMatch(definition -> definition.contains("USING gist"));

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(schema.indexDefinitions(AREA_TABLE))
                .as("indexes after the update")
                .containsExactlyInAnyOrderElementsOf(indexesBefore);
    }

    /** Number of changesets applied after the given one, i.e. 0011 and any later changeset. */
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
