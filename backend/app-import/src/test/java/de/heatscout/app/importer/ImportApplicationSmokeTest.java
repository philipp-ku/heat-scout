package de.heatscout.app.importer;

import static org.assertj.core.api.Assertions.assertThat;

import de.heatscout.adapters.shared.postgis.PostgisContainers;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.util.ClassUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Smoke test of the import process (ADR-0008): it starts against PostGIS without a web server and
 * exits with code 0. The API owns the schema (#23), so the import process never runs migrations.
 * {@code main} is expected to call {@code System.exit(run(args))}, so the test calls {@code run}
 * directly instead of terminating the test JVM.
 */
@Testcontainers
class ImportApplicationSmokeTest {

    /** Liquibase creates its tracking table in lower case on PostgreSQL. */
    private static final String LIQUIBASE_CHANGELOG_TABLE = "databasechangelog";

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Test
    void givenEmptyPostgis_whenImportProcessRuns_thenExitCodeIsZero() {
        int exitCode = runImportAgainstPostgis();

        assertThat(exitCode).isZero();
    }

    @Test
    void givenEmptyPostgis_whenImportProcessRuns_thenNoMigrationIsApplied() throws SQLException {
        runImportAgainstPostgis();

        assertThat(tableExists(LIQUIBASE_CHANGELOG_TABLE))
                .as("Liquibase changelog table created by the import process")
                .isFalse();
    }

    @Test
    void givenImportClasspath_whenCheckingForAWebStack_thenNoServletOrReactiveWebServerIsPresent() {
        ClassLoader classLoader = ImportApplication.class.getClassLoader();

        assertThat(ClassUtils.isPresent("org.springframework.web.servlet.DispatcherServlet", classLoader))
                .as("Spring MVC on the classpath")
                .isFalse();
        assertThat(ClassUtils.isPresent("org.springframework.web.reactive.DispatcherHandler", classLoader))
                .as("Spring WebFlux on the classpath")
                .isFalse();
        assertThat(ClassUtils.isPresent("jakarta.servlet.Servlet", classLoader))
                .as("Servlet API on the classpath")
                .isFalse();
    }

    private static int runImportAgainstPostgis() {
        return ImportApplication.run(
                "--spring.datasource.url=" + POSTGIS.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGIS.getUsername(),
                "--spring.datasource.password=" + POSTGIS.getPassword());
    }

    private static boolean tableExists(String tableName) throws SQLException {
        String sql = """
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema = current_schema() AND table_name = ?
                """;
        try (Connection connection = DriverManager.getConnection(
                        POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, tableName);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getInt(1) > 0;
            }
        }
    }
}
