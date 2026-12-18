package de.heatscout.app.importer;

import static de.heatscout.adapters.importing.berlin.WfsFixtures.AA_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AB_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AC_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AD_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AE_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.load;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.page;
import static org.assertj.core.api.Assertions.assertThat;

import de.heatscout.adapters.importing.berlin.BerlinHeatSupplyAreaSource;
import de.heatscout.adapters.importing.wfs.WfsStubServer;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.heatscout.adapters.shared.postgis.PostgisContainers;
import de.heatscout.adapters.shared.postgis.PostgisSchema;
import de.heatscout.usecases.importing.License;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.util.ClassUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * End-to-end test of the import process (ADR-0008, #25, #52): it runs without a web server against PostGIS
 * and a stubbed Berlin WFS, stores a new active data version with the Berlin source metadata and exits
 * with code 0, or keeps the
 * previous version and exits with code 1 if the WFS fails. The API owns the schema (#23), so the test
 * applies it without Liquibase and the import process never runs migrations. {@code main} is expected
 * to call {@code System.exit(run(args))}, so the test calls {@code run} directly instead of terminating
 * the test JVM.
 */
@Testcontainers
class ImportApplicationTest {

    /** Liquibase creates its tracking table in lower case on PostgreSQL. */
    private static final String LIQUIBASE_CHANGELOG_TABLE = "databasechangelog";

    private static final String BERLIN_SOURCE_ID = "DS-BER-01";
    private static final ZoneId BERLIN_ZONE = ZoneId.of("Europe/Berlin");
    private static final Pattern NUMBER_MATCHED = Pattern.compile("numberMatched=\"([^\"]*)\"");
    private static final Map<String, String> BERLIN_LAYERS = Map.of(
            "waermeplanung:ae_waermeversorgungsgeb_2025", load(AE_THREE_AREAS),
            "waermeplanung:ad_waermeversorgungsgeb_2030", load(AD_THREE_AREAS),
            "waermeplanung:ac_waermeversorgungsgeb_2035", load(AC_THREE_AREAS),
            "waermeplanung:ab_waermeversorgungsgeb_2040", load(AB_THREE_AREAS),
            "waermeplanung:aa_waermeversorgungsgeb_2045", load(AA_THREE_AREAS));

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private final List<WfsStubServer> stubs = new ArrayList<>();

    @BeforeAll
    static void createSchema() {
        PostgisSchema.apply(POSTGIS);
    }

    @BeforeEach
    void cleanTables() throws SQLException {
        execute("TRUNCATE data_version CASCADE");
    }

    @AfterEach
    void stopStubs() {
        stubs.forEach(WfsStubServer::close);
    }

    @Test
    void givenReachableWfs_whenImportProcessRuns_thenExitCodeIsZeroAndOneActiveVersionWithAllAreasIsStored()
            throws SQLException {
        int exitCode = runImportAgainst(berlinWfs());

        assertThat(exitCode).isZero();
        assertThat(singleLong("SELECT count(*) FROM data_version WHERE source_id = ? AND status = 'ACTIVE'"))
                .isEqualTo(1);
        assertThat(singleLong("SELECT count(*) FROM heat_supply_area a JOIN data_version v ON v.id = a.data_version_id"
                        + " WHERE v.source_id = ? AND v.status = 'ACTIVE'"))
                .isEqualTo(3);
        assertThat(singleLong("SELECT count(*) FROM supply_statement s JOIN heat_supply_area a ON a.id = s.area_id"
                        + " JOIN data_version v ON v.id = a.data_version_id"
                        + " WHERE v.source_id = ? AND v.status = 'ACTIVE'"))
                .isEqualTo(15);
    }

    @Test
    void
            givenReachableWfs_whenImportProcessRuns_thenTheActiveVersionHoldsTheBerlinLicenseNoAttributionAndTodayAsImportDate()
                    throws SQLException {
        LocalDate before = LocalDate.now(BERLIN_ZONE);

        int exitCode = runImportAgainst(berlinWfs());

        LocalDate after = LocalDate.now(BERLIN_ZONE);
        assertThat(exitCode).isZero();
        License berlinLicense = BerlinHeatSupplyAreaSource.DESCRIPTION.license();
        try (Connection connection = connect();
                PreparedStatement statement = connection.prepareStatement("""
                        SELECT license_id, license_name, license_url, attribution_text, data_date, data_date_kind
                        FROM data_version WHERE source_id = ? AND status = 'ACTIVE'
                        """)) {
            statement.setString(1, BERLIN_SOURCE_ID);
            try (ResultSet result = statement.executeQuery()) {
                assertThat(result.next()).as("active Berlin version exists").isTrue();
                assertThat(result.getString("license_id")).isEqualTo(berlinLicense.id());
                assertThat(result.getString("license_name")).isEqualTo(berlinLicense.name());
                assertThat(result.getString("license_url"))
                        .isEqualTo(berlinLicense.url().toString());
                assertThat(result.getString("attribution_text")).isNull();
                // Between the dates before and after the run, so the test also passes across midnight.
                assertThat(result.getObject("data_date", LocalDate.class)).isBetween(before, after);
                assertThat(result.getString("data_date_kind")).isEqualTo("IMPORT_DATE");
            }
        }
    }

    @Test
    void givenAnActiveVersion_whenWfsAnswersHttp500_thenExitCodeIsOneAndThePreviousVersionStaysTheOnlyActiveOne()
            throws SQLException {
        assertThat(runImportAgainst(berlinWfs())).isZero();
        long activeVersionId = singleLong("SELECT id FROM data_version WHERE source_id = ? AND status = 'ACTIVE'");

        int exitCode = runImportAgainst(wfsAnswering(request -> StubResponse.status(500, "")));

        assertThat(exitCode).isEqualTo(1);
        assertThat(singleLong("SELECT id FROM data_version WHERE source_id = ? AND status = 'ACTIVE'"))
                .isEqualTo(activeVersionId);
        assertThat(singleLong("SELECT count(*) FROM data_version WHERE source_id = ?"))
                .as("data versions after the failed run (the source is read before anything is written)")
                .isEqualTo(1);
        assertThat(singleLong("SELECT count(*) FROM heat_supply_area WHERE data_version_id IN"
                        + " (SELECT id FROM data_version WHERE source_id = ?)"))
                .isEqualTo(3);
    }

    @Test
    void givenSchemaAppliedWithoutLiquibase_whenImportProcessRuns_thenNoMigrationIsApplied() throws SQLException {
        runImportAgainst(berlinWfs());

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

    private static int runImportAgainst(WfsStubServer wfs) {
        return ImportApplication.run(
                "--spring.datasource.url=" + POSTGIS.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGIS.getUsername(),
                "--spring.datasource.password=" + POSTGIS.getPassword(),
                "--heatscout.import.berlin.wfs.base-url=" + wfs.baseUrl());
    }

    /** Serves the recorded three-areas response of each layer as its only page. */
    private WfsStubServer berlinWfs() {
        return wfsAnswering(request -> {
            String body = BERLIN_LAYERS.get(request.parameter("TYPENAMES"));
            return request.startIndex() == 0 ? StubResponse.ok(body) : StubResponse.ok(emptyPageLike(body));
        });
    }

    private WfsStubServer wfsAnswering(Function<StubRequest, StubResponse> responder) {
        WfsStubServer stub = WfsStubServer.start(responder);
        stubs.add(stub);
        return stub;
    }

    private static String emptyPageLike(String body) {
        Matcher matcher = NUMBER_MATCHED.matcher(body);
        String numberMatched = matcher.find() ? matcher.group(1) : "0";
        return page(body, numberMatched, List.of());
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
    }

    private static void execute(String sql) throws SQLException {
        try (Connection connection = connect();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.execute();
        }
    }

    /** Runs a query with the Berlin source id as its only parameter and returns the single long result. */
    private static long singleLong(String sql) throws SQLException {
        try (Connection connection = connect();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, BERLIN_SOURCE_ID);
            try (ResultSet result = statement.executeQuery()) {
                assertThat(result.next()).as("query returned a row: " + sql).isTrue();
                long value = result.getLong(1);
                assertThat(result.next())
                        .as("query returned exactly one row: " + sql)
                        .isFalse();
                return value;
            }
        }
    }

    private static boolean tableExists(String tableName) throws SQLException {
        String sql = """
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema = current_schema() AND table_name = ?
                """;
        try (Connection connection = connect();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, tableName);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && result.getInt(1) > 0;
            }
        }
    }
}
