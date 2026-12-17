package de.heatscout.app.api.schema;

import static org.assertj.core.api.Assertions.assertThat;

import de.heatscout.adapters.shared.postgis.PostgisContainers;
import de.heatscout.app.api.ApiApplication;
import java.sql.Connection;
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
 * Rollback of the heat supply schema (#23, ADR-0010): every changeset has a working {@code
 * --rollback}, so rolling back all changesets and updating again succeeds.
 */
@Testcontainers
@SpringBootTest(classes = ApiApplication.class, webEnvironment = WebEnvironment.NONE)
class HeatSupplySchemaRollbackTest {

    /** Master changelog of the module {@code adapters}, as agreed in the plan of #23. */
    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";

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
