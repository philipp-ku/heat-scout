package de.myheatplan.app.importer;

import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AA_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AB_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AC_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AD_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AE_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_EXISTING_NETWORK;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_PLANNED_EXTENSION;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.load;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.page;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.pageWithKeys;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.replaceOnce;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.hits;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.adapters.importing.berlin.BerlinAddressSource;
import de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures;
import de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures;
import de.myheatplan.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures;
import de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures;
import de.myheatplan.adapters.importing.berlin.BerlinHeatSupplyAreaSource;
import de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures;
import de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures;
import de.myheatplan.adapters.importing.hamburg.HamburgHeatSupplyAreaSource;
import de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsSettings;
import de.myheatplan.adapters.importing.wfs.WfsStubServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.adapters.shared.postgis.PostgisSchema;
import de.myheatplan.domain.shared.License;
import de.myheatplan.usecases.importing.MaxAreaDrop;
import java.net.URI;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.util.ClassUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * End-to-end test of the import process (ADR-0008, #25, #52, #51, #58, #59, #60, #69, #70, #102, #103, #113, #146, #144, #110, #159): it runs without a web server against
 * PostGIS and stubbed Berlin and Hamburg WFS. Each run imports the one source selected by {@code
 * --source=<name>}, stores a new active data version with the source metadata of that source and exits with
 * code 0, keeps the previous version and exits with code 1 if the WFS fails, the database is unreachable or the
 * run reads implausibly few areas (#59),
 * and exits with code 2 before the Spring context starts if the source argument is missing or unknown (#57).
 * {@code --list-sources} prints the known source names without starting the context (#60). The API owns the schema (#23), so the test
 * applies it without Liquibase and the import process never runs migrations. {@code main} is expected to
 * call {@code System.exit(run(args))}, so the test calls {@code run} directly instead of terminating the
 * test JVM.
 */
@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class ImportApplicationTest {

    /** Liquibase creates its tracking table in lower case on PostgreSQL. */
    private static final String LIQUIBASE_CHANGELOG_TABLE = "databasechangelog";

    private static final String BERLIN_SOURCE_ID = "DS-BER-01";

    /** The credit that docs/data-sources.md requires for DS-BER-01 (#130). */
    private static final String BERLIN_HEAT_PLAN_ATTRIBUTION =
            "Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz,"
                    + " restliche Daten: Geoportal / Wärmeplanung";

    private static final String HAMBURG_SOURCE_ID = "DS-HH-04";
    private static final String SOURCE_BERLIN = "--source=berlin";
    private static final String SOURCE_HAMBURG = "--source=hamburg";
    private static final String SOURCE_BERLIN_ADDRESSES = "--source=berlin-addresses";
    private static final String BERLIN_ADDRESSES_SOURCE_ID = "DS-BER-02";
    private static final String SOURCE_HAMBURG_ADDRESSES = "--source=hamburg-addresses";
    private static final String HAMBURG_ADDRESSES_SOURCE_ID = "DS-HH-05";
    private static final int HAMBURG_ADDRESS_BATCH_SIZE = 2;
    private static final String SOURCE_HAMBURG_HEAT_PUMP_POTENTIAL = "--source=hamburg-heat-pump-potential";
    private static final String HAMBURG_HEAT_PUMP_POTENTIAL_SOURCE_ID = "DS-HH-03";
    private static final String SOURCE_HAMBURG_HEATING_MIX = "--source=hamburg-heating-mix";
    private static final String HEATING_MIX_SOURCE_ID = "DS-HH-01";
    private static final String SOURCE_BERLIN_BUILDINGS = "--source=berlin-buildings";
    private static final String HEAT_SUPPLY_AREAS = "HEAT_SUPPLY_AREAS";
    private static final String BUILDINGS = "BUILDINGS";
    private static final int BUILDINGS_PAGE_SIZE = 2;
    private static final String SOURCE_BERLIN_GEOTHERMAL_PERMISSION = "--source=berlin-geothermal-permission";
    private static final String GEOTHERMAL_SOURCE_ID = "DS-BER-03";
    private static final String SOURCE_BERLIN_GROUND_SOURCE_YIELD = "--source=berlin-ground-source-yield";
    private static final String YIELD_SOURCE_ID = "DS-BER-05";
    private static final int YIELD_PAGE_SIZE = 2;
    private static final int GEOTHERMAL_PAGE_SIZE = 2;
    private static final String SOURCE_BERLIN_SOLAR_POTENTIAL = "--source=berlin-solar-potential";
    private static final String BERLIN_SOLAR_SOURCE_ID = "DS-BER-04";
    private static final int SOLAR_PAGE_SIZE = 2;
    private static final String SOURCE_HAMBURG_SOLAR_POTENTIAL = "--source=hamburg-solar-potential";
    private static final String HAMBURG_SOLAR_SOURCE_ID = "DS-HH-06";
    private static final int HAMBURG_SOLAR_BATCH_SIZE = 2;
    /**
     * Street names and districts of the recorded Hamburg addresses in the spellings the import produces (source value
     * and normalised search text), the raw suffixes and the source keys, which contain the house number and suffix;
     * none of them may be logged (#70, NFR-001). Bare house numbers and postcodes are not checked on their own, see
     * {@link #ADDRESS_TEXTS}.
     */
    private static final List<String> HAMBURG_ADDRESS_TEXTS = List.of(
            "Rathausmarkt",
            "rathausmarkt",
            "Abbestraße",
            "abbestr",
            "Gazellenkamp",
            "gazellenkamp",
            "Allermöher Deich",
            "allermoeher",
            "Hamburg-Altstadt",
            "Ottensen",
            "Lokstedt",
            "a bahnhof",
            "pav.2a",
            HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_1,
            HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_0_PAV_2A,
            HamburgAddressWfsFixtures.KEY_ABBESTRASSE_44_HTH);
    /** The known source names as listed in usage errors (#57). */
    private static final String KNOWN_SOURCES =
            "berlin, berlin-addresses, berlin-buildings, berlin-geothermal-permission,"
                    + " berlin-ground-source-yield, berlin-solar-potential,"
                    + " hamburg, hamburg-addresses, hamburg-heat-pump-potential, hamburg-heating-mix,"
                    + " hamburg-solar-potential";
    /**
     * Street names and a district of the recorded addresses in every spelling the import produces (source value and
     * normalised search text); none of them may be logged (#69 criterion 5, NFR-001). Bare house
     * numbers or postcodes are not checked on their own: they also occur in timestamps, ports and container ids of
     * the log; a logged address would show its street name.
     */
    private static final List<String> ADDRESS_TEXTS = List.of(
            "Werderstraße", "werderstr", "Werderstr", "Rathausstraße", "rathausstr", "Rathausstr", "Hakenfelde");
    /**
     * Matches the line Spring Boot logs once the context has started (#57 criterion 3: usage errors come
     * before it). It names the deduced main class, which is the Gradle test worker in tests, so the class
     * name is not part of the pattern.
     */
    private static final String CONTEXT_STARTED = "Started \\S+ in ";

    /** Trigger that makes every deletion of a data version fail, so the cleanup fails (#58 criterion 3). */
    private static final String BLOCK_DELETE_TRIGGER = "block_data_version_delete";

    private static final String BLOCK_DELETE_MESSAGE = "deleting data versions blocked by the test";

    private static final int HAMBURG_AREAS = HamburgWfsFixtures.KEYS_IN_DOCUMENT_ORDER.size();
    private static final ZoneId BERLIN_ZONE = ZoneId.of("Europe/Berlin");
    private static final int ADDRESS_PAGE_SIZE = 2;
    private static final Pattern NUMBER_MATCHED = Pattern.compile("numberMatched=\"([^\"]*)\"");
    private static final Map<String, String> BERLIN_LAYERS = Map.of(
            "waermeplanung:ae_waermeversorgungsgeb_2025", load(AE_THREE_AREAS),
            "waermeplanung:ad_waermeversorgungsgeb_2030", load(AD_THREE_AREAS),
            "waermeplanung:ac_waermeversorgungsgeb_2035", load(AC_THREE_AREAS),
            "waermeplanung:ab_waermeversorgungsgeb_2040", load(AB_THREE_AREAS),
            "waermeplanung:aa_waermeversorgungsgeb_2045", load(AA_THREE_AREAS));
    /** The Berlin layers with only two of the three areas, i.e. fewer than 80 % of them (#59). */
    private static final Map<String, String> BERLIN_LAYERS_TWO_AREAS = twoOfThreeAreas(BERLIN_LAYERS);

    private static final String BERLIN_MAX_AREA_DROP_PERCENT = "--myheatplan.import.max-area-drop-percent.berlin=";

    private static final String LIST_SOURCES = "--list-sources";
    private static final String BERLIN_LAYER_2030 = "waermeplanung:ad_waermeversorgungsgeb_2030";
    private static final String BERLIN_VALUE_2030_BEFORE =
            "<waermeplanung:wvg_2030>Prüfgebiet - hohe Wärmenetzeignung</waermeplanung:wvg_2030>";
    private static final String BERLIN_VALUE_2030_AFTER =
            "<waermeplanung:wvg_2030>Gebiet der dezentralen Versorgung</waermeplanung:wvg_2030>";
    /**
     * The Berlin layers with one changed value: the 2030 category of the planned extension area changes from a
     * possible heat network to decentralised supply; no area is removed, so the #59 check accepts the run.
     */
    private static final Map<String, String> BERLIN_LAYERS_ONE_CHANGED_CATEGORY =
            withChangedCategory2030(BERLIN_LAYERS);

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private final List<WfsStubServer> stubs = new ArrayList<>();

    @TempDir
    private Path hamburgDownloadDirectory;

    @BeforeAll
    static void createSchema() {
        PostgisSchema.apply(POSTGIS);
    }

    @BeforeEach
    void cleanTables() throws SQLException {
        execute("DROP TRIGGER IF EXISTS " + BLOCK_DELETE_TRIGGER + " ON data_version");
        execute("TRUNCATE data_version CASCADE");
    }

    @AfterEach
    void stopStubs() {
        stubs.forEach(WfsStubServer::close);
    }

    @Test
    void givenReachableWfs_whenImportProcessRuns_thenExitCodeIsZeroAndOneActiveVersionWithAllAreasIsStored()
            throws SQLException {
        int exitCode = runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN);

        assertThat(exitCode).isZero();
        assertThat(activeVersionCount(BERLIN_SOURCE_ID)).isEqualTo(1);
        assertThat(activeAreaCount(BERLIN_SOURCE_ID)).isEqualTo(3);
        assertThat(activeStatementCount(BERLIN_SOURCE_ID)).isEqualTo(15);
    }

    @Test
    void
            givenReachableWfs_whenImportProcessRuns_thenTheActiveVersionHoldsTheBerlinLicenseAttributionAndTodayAsImportDate()
                    throws SQLException {
        LocalDate before = LocalDate.now(BERLIN_ZONE);

        int exitCode = runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN);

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
                assertThat(result.getString("attribution_text")).isEqualTo(BERLIN_HEAT_PLAN_ATTRIBUTION);
                // Between the dates before and after the run, so the test also passes across midnight.
                assertThat(result.getObject("data_date", LocalDate.class)).isBetween(before, after);
                assertThat(result.getString("data_date_kind")).isEqualTo("IMPORT_DATE");
            }
        }
    }

    @Test
    void givenAnActiveVersion_whenWfsAnswersHttp500_thenExitCodeIsOneAndThePreviousVersionStaysTheOnlyActiveOne()
            throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        long activeVersionId = activeVersionId(BERLIN_SOURCE_ID);

        int exitCode = runImport(wfsAnswering(request -> StubResponse.status(500, "")), hamburgWfs(), SOURCE_BERLIN);

        assertThat(exitCode).isEqualTo(1);
        assertThat(activeVersionId(BERLIN_SOURCE_ID)).isEqualTo(activeVersionId);
        assertThat(versionCount(BERLIN_SOURCE_ID))
                .as("data versions after the failed run (the source is read before anything is written)")
                .isEqualTo(1);
        assertThat(singleLong(
                        "SELECT count(*) FROM heat_supply_area WHERE data_version_id IN"
                                + " (SELECT id FROM data_version WHERE source_id = ?)",
                        BERLIN_SOURCE_ID))
                .isEqualTo(3);
    }

    @Test
    void givenSchemaAppliedWithoutLiquibase_whenImportProcessRuns_thenNoMigrationIsApplied() throws SQLException {
        runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN);

        assertThat(tableExists(LIQUIBASE_CHANGELOG_TABLE))
                .as("Liquibase changelog table created by the import process")
                .isFalse();
    }

    // --- #51 criterion 1 and 2: a Hamburg run imports Hamburg only ---

    @Test
    void
            givenAnActiveBerlinVersion_whenImportRunsWithSourceHamburg_thenOneActiveHamburgVersionWithTheFixtureAreasIsStored()
                    throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();

        int exitCode = runImport(berlinWfs(), hamburgWfs(), SOURCE_HAMBURG);

        assertThat(exitCode).isZero();
        assertThat(versionCount(HAMBURG_SOURCE_ID)).isEqualTo(1);
        assertThat(activeVersionCount(HAMBURG_SOURCE_ID)).isEqualTo(1);
        assertThat(activeAreaCount(HAMBURG_SOURCE_ID)).isEqualTo(HAMBURG_AREAS);
        assertThat(activeStatementCount(HAMBURG_SOURCE_ID)).isEqualTo(HAMBURG_AREAS);
        assertThat(singleLong(
                        "SELECT count(*) FROM supply_statement s JOIN heat_supply_area a ON a.id = s.area_id"
                                + " JOIN data_version v ON v.id = a.data_version_id"
                                + " WHERE v.source_id = ? AND v.status = 'ACTIVE'"
                                + " AND s.kind = 'TARGET' AND s.reference_year = 2040 AND a.city = 'HAMBURG'",
                        HAMBURG_SOURCE_ID))
                .as("one TARGET statement for 2040 per Hamburg area")
                .isEqualTo(HAMBURG_AREAS);
    }

    @Test
    void givenSourceHamburg_whenImportProcessRuns_thenTheHamburgGeometriesAreValidMultipolygonsInEpsg4326()
            throws SQLException {
        int exitCode = runImport(berlinWfs(), hamburgWfs(), SOURCE_HAMBURG);

        assertThat(exitCode).isZero();
        assertThat(singleLong(
                        "SELECT count(*) FROM heat_supply_area a JOIN data_version v ON v.id = a.data_version_id"
                                + " WHERE v.source_id = ? AND v.status = 'ACTIVE' AND ST_SRID(a.geom) = 4326"
                                + " AND GeometryType(a.geom) = 'MULTIPOLYGON' AND ST_IsValid(a.geom)",
                        HAMBURG_SOURCE_ID))
                .isEqualTo(HAMBURG_AREAS);
    }

    @Test
    void givenSourceHamburg_whenImportProcessRuns_thenTheActiveVersionHoldsTheHamburgLicenseAndAttribution()
            throws SQLException {
        int exitCode = runImport(berlinWfs(), hamburgWfs(), SOURCE_HAMBURG);

        assertThat(exitCode).isZero();
        License hamburgLicense = HamburgHeatSupplyAreaSource.DESCRIPTION.license();
        try (Connection connection = connect();
                PreparedStatement statement = connection.prepareStatement("""
                        SELECT license_id, license_url, attribution_text, data_date_kind
                        FROM data_version WHERE source_id = ? AND status = 'ACTIVE'
                        """)) {
            statement.setString(1, HAMBURG_SOURCE_ID);
            try (ResultSet result = statement.executeQuery()) {
                assertThat(result.next()).as("active Hamburg version exists").isTrue();
                assertThat(result.getString("license_id")).isEqualTo(hamburgLicense.id());
                assertThat(result.getString("license_url"))
                        .isEqualTo(hamburgLicense.url().toString());
                assertThat(result.getString("attribution_text"))
                        .isEqualTo(HamburgHeatSupplyAreaSource.DESCRIPTION
                                .attributionText()
                                .orElseThrow());
                assertThat(result.getString("data_date_kind")).isEqualTo("IMPORT_DATE");
            }
        }
    }

    @Test
    void givenAnActiveBerlinVersion_whenImportRunsWithSourceHamburg_thenBerlinIsUntouchedAndItsWfsIsNotCalled()
            throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        long berlinVersionId = activeVersionId(BERLIN_SOURCE_ID);
        WfsStubServer berlin = berlinWfs();

        int exitCode = runImport(berlin, hamburgWfs(), SOURCE_HAMBURG);

        assertThat(exitCode).isZero();
        assertThat(berlin.requests()).as("requests to the Berlin WFS").isEmpty();
        assertThat(activeVersionId(BERLIN_SOURCE_ID)).isEqualTo(berlinVersionId);
        assertThat(versionCount(BERLIN_SOURCE_ID)).isEqualTo(1);
        assertThat(activeAreaCount(BERLIN_SOURCE_ID)).isEqualTo(3);
    }

    @Test
    void givenAnActiveHamburgVersion_whenImportRunsWithSourceBerlin_thenHamburgIsUntouchedAndItsWfsIsNotCalled()
            throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_HAMBURG)).isZero();
        long hamburgVersionId = activeVersionId(HAMBURG_SOURCE_ID);
        WfsStubServer hamburg = hamburgWfs();

        int exitCode = runImport(berlinWfs(), hamburg, SOURCE_BERLIN);

        assertThat(exitCode).isZero();
        assertThat(hamburg.requests()).as("requests to the Hamburg WFS").isEmpty();
        assertThat(activeVersionCount(BERLIN_SOURCE_ID)).isEqualTo(1);
        assertThat(activeVersionId(HAMBURG_SOURCE_ID)).isEqualTo(hamburgVersionId);
        assertThat(versionCount(HAMBURG_SOURCE_ID)).isEqualTo(1);
        assertThat(activeAreaCount(HAMBURG_SOURCE_ID)).isEqualTo(HAMBURG_AREAS);
    }

    // --- #51 criterion 3: a failing Hamburg run keeps the previous Hamburg version ---

    @Test
    void givenAnActiveHamburgVersion_whenHamburgWfsAnswersHttp500_thenExitCodeIsOneAndThePreviousVersionStaysActive()
            throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_HAMBURG)).isZero();
        long activeVersionId = activeVersionId(HAMBURG_SOURCE_ID);

        int exitCode = runImport(berlinWfs(), wfsAnswering(request -> StubResponse.status(500, "")), SOURCE_HAMBURG);

        assertThat(exitCode).isEqualTo(1);
        assertThat(activeVersionId(HAMBURG_SOURCE_ID)).isEqualTo(activeVersionId);
        assertThat(activeVersionCount(HAMBURG_SOURCE_ID)).isEqualTo(1);
        assertThat(versionCount(HAMBURG_SOURCE_ID))
                .as("Hamburg data versions after the failed run (the source is read before anything is written)")
                .isEqualTo(1);
        assertThat(activeAreaCount(HAMBURG_SOURCE_ID)).isEqualTo(HAMBURG_AREAS);
    }

    // --- #58 criterion 1 and 2: old data versions are deleted after a successful run ---

    @Test
    void givenThreeBerlinRunsInARow_whenTheThirdRunEnds_thenOnlyItsActiveVersionAndTheSecondAsSupersededRemain(
            CapturedOutput output) throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        long first = activeVersionId(BERLIN_SOURCE_ID);
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        long second = activeVersionId(BERLIN_SOURCE_ID);

        int exitCode = runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN);

        assertThat(exitCode).isZero();
        long third = activeVersionId(BERLIN_SOURCE_ID);
        assertThat(versionCount(BERLIN_SOURCE_ID)).isEqualTo(2);
        assertThat(singleLong(
                        "SELECT id FROM data_version WHERE source_id = ? AND status = 'SUPERSEDED'", BERLIN_SOURCE_ID))
                .isEqualTo(second);
        assertThat(third).isNotIn(first, second);
        assertThat(singleLong("SELECT count(*) FROM data_version WHERE id = " + first))
                .as("rows of the first version")
                .isZero();
        assertThat(singleLong("SELECT count(*) FROM heat_supply_area WHERE data_version_id = " + first))
                .as("areas of the first version")
                .isZero();
        assertThat(output).contains("deleted 1 old data versions");
    }

    @Test
    void givenBerlinVersionsIncludingAnOrphan_whenHamburgRunsThreeTimes_thenTheBerlinVersionsAreUnchanged()
            throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        execute("""
                INSERT INTO data_version (source_id, data_set, status, license_id, license_name, license_url,
                                          data_date, data_date_kind)
                VALUES ('DS-BER-01', 'HEAT_SUPPLY_AREAS', 'IMPORTING', 'dl-de/zero-2-0',
                        'Datenlizenz Deutschland – Zero – Version 2.0', 'https://www.govdata.de/dl-de/zero-2-0', DATE '2026-12-18', 'IMPORT_DATE')
                """);
        List<String> berlinBefore = versionsOf(BERLIN_SOURCE_ID);

        for (int run = 1; run <= 3; run++) {
            assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_HAMBURG))
                    .as("exit code of Hamburg run %d", run)
                    .isZero();
        }

        assertThat(berlinBefore).hasSize(3);
        assertThat(versionsOf(BERLIN_SOURCE_ID)).isEqualTo(berlinBefore);
        assertThat(versionCount(HAMBURG_SOURCE_ID))
                .as("Hamburg versions after its own cleanup")
                .isEqualTo(2);
    }

    // --- #119 criteria 2 and 6: an import leaves the other data sets of its source alone ---

    @Test
    void givenAnActiveVersionOfAnotherDataSetOfTheSource_whenTheBerlinImportRuns_thenItSucceedsAndBothAreActive()
            throws SQLException {
        execute("""
                INSERT INTO data_version (source_id, data_set, status, activated_at, license_id, license_name,
                                          license_url, data_date, data_date_kind)
                VALUES ('DS-BER-01', 'ADDRESSES', 'ACTIVE', now(), 'dl-de/zero-2-0',
                        'Datenlizenz Deutschland – Zero – Version 2.0', 'https://www.govdata.de/dl-de/zero-2-0',
                        DATE '2026-12-18', 'IMPORT_DATE')
                """);
        long otherDataSet = activeVersionId(BERLIN_SOURCE_ID);

        int exitCode = runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN);

        assertThat(exitCode).isZero();
        assertThat(statusOf(otherDataSet)).as("version of the other data set").isEqualTo("ACTIVE");
        assertThat(singleLong(
                        "SELECT count(*) FROM data_version WHERE source_id = ? AND data_set = 'HEAT_SUPPLY_AREAS'"
                                + " AND status = 'ACTIVE'",
                        BERLIN_SOURCE_ID))
                .isEqualTo(1);
        assertThat(activeAreaCount(BERLIN_SOURCE_ID)).isEqualTo(3);
    }

    // --- #58 criterion 3: a failing cleanup keeps the new version and the run successful ---

    @Test
    void givenTheCleanupFails_whenTheImportRuns_thenExitCodeIsZeroTheNewVersionIsActiveAndAWarningIsLogged(
            CapturedOutput output) throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        long previous = activeVersionId(BERLIN_SOURCE_ID);
        blockDeletingDataVersions();

        int exitCode = runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN);

        assertThat(exitCode).isZero();
        assertThat(activeVersionId(BERLIN_SOURCE_ID)).isNotEqualTo(previous);
        assertThat(activeAreaCount(BERLIN_SOURCE_ID)).isEqualTo(3);
        assertThat(versionCount(BERLIN_SOURCE_ID))
                .as("no version deleted by the failed cleanup")
                .isEqualTo(3);
        // The WARN line names the failure; the database message may follow on a later line of the same entry.
        assertThat(output)
                .containsPattern("(?s)\\bWARN\\b[^\\n]*cleanup of old data versions failed: .*" + BLOCK_DELETE_MESSAGE);
    }

    // --- #59 criterion 1: a run with an implausible drop in areas is rejected ---

    @Test
    void
            givenAnActiveBerlinVersionWithThreeAreas_whenTheWfsReturnsOnlyTwo_thenExitCodeIsOneAFailedVersionWithTwoAreasExistsAndTheOldOneStaysTheOnlyActiveOne(
                    CapturedOutput output) throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        long activeVersionId = activeVersionId(BERLIN_SOURCE_ID);

        int exitCode = runImport(berlinWfsWithTwoAreas(), hamburgWfs(), SOURCE_BERLIN);

        assertThat(exitCode).isEqualTo(1);
        assertThat(activeVersionId(BERLIN_SOURCE_ID)).isEqualTo(activeVersionId);
        assertThat(activeVersionCount(BERLIN_SOURCE_ID)).isEqualTo(1);
        assertThat(activeAreaCount(BERLIN_SOURCE_ID)).isEqualTo(3);
        assertThat(singleLong(
                        "SELECT count(*) FROM data_version WHERE source_id = ? AND status = 'FAILED'",
                        BERLIN_SOURCE_ID))
                .isEqualTo(1);
        assertThat(singleLong(
                        "SELECT count(*) FROM heat_supply_area a JOIN data_version v ON v.id = a.data_version_id"
                                + " WHERE v.source_id = ? AND v.status = 'FAILED'",
                        BERLIN_SOURCE_ID))
                .as("areas kept in the rejected version")
                .isEqualTo(2);
        assertThat(output)
                .contains("Import failed")
                .contains(BERLIN_SOURCE_ID)
                .contains("2 areas")
                .contains("3 areas");
    }

    // --- #59 criterion 4: the threshold is configured per source ---

    @Test
    void
            givenABerlinMaxAreaDropOf50Percent_whenTheWfsReturnsOnlyTwoOfThreeAreas_thenExitCodeIsZeroAndTheNewVersionIsActive()
                    throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        long previous = activeVersionId(BERLIN_SOURCE_ID);

        int exitCode =
                runImport(berlinWfsWithTwoAreas(), hamburgWfs(), SOURCE_BERLIN, BERLIN_MAX_AREA_DROP_PERCENT + "50");

        assertThat(exitCode).isZero();
        assertThat(activeVersionId(BERLIN_SOURCE_ID)).isNotEqualTo(previous);
        assertThat(activeVersionCount(BERLIN_SOURCE_ID)).isEqualTo(1);
        assertThat(activeAreaCount(BERLIN_SOURCE_ID)).isEqualTo(2);
    }

    @Test
    void givenNoMaxAreaDropConfigured_whenTheContextStarts_thenBothSourcesUseTheDefaultOf20Percent() {
        try (ConfigurableApplicationContext context = startContext()) {
            ImportPlausibilityProperties properties = context.getBean(ImportPlausibilityProperties.class);

            assertThat(properties.maxAreaDropPercent())
                    .containsEntry(ImportSourceNames.BERLIN, MaxAreaDrop.DEFAULT_PERCENT)
                    .containsEntry(ImportSourceNames.HAMBURG, MaxAreaDrop.DEFAULT_PERCENT);
        }
    }

    @Test
    void givenAMaxAreaDropOf101Percent_whenTheContextStarts_thenItDoesNotStart() {
        assertThatThrownBy(() -> startAndCloseContext(BERLIN_MAX_AREA_DROP_PERCENT + "101"))
                .hasRootCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void givenAMaxAreaDropOfMinus1Percent_whenTheContextStarts_thenItDoesNotStart() {
        assertThatThrownBy(() -> startAndCloseContext(BERLIN_MAX_AREA_DROP_PERCENT + "-1"))
                .hasRootCauseInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void givenNoMaxAreaDropForBerlin_whenTheContextStarts_thenItDoesNotStartAndNamesTheMissingProperty() {
        assertThatThrownBy(() -> startAndCloseContext(BERLIN_MAX_AREA_DROP_PERCENT))
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .rootCause()
                .hasMessageContaining("myheatplan.import.max-area-drop-percent.berlin must be set");
    }

    // --- #51 decision 1: usage errors end with exit code 2 and write nothing ---

    @Test
    void givenNoSourceArgument_whenImportProcessRuns_thenExitCodeIsTwoNothingIsWrittenAndTheKnownSourcesAreLogged(
            CapturedOutput output) throws SQLException {
        WfsStubServer berlin = berlinWfs();
        WfsStubServer hamburg = hamburgWfs();

        int exitCode = runImport(berlin, hamburg);

        assertThat(exitCode).isEqualTo(2);
        assertThat(totalVersionCount()).as("data versions after a usage error").isZero();
        assertThat(berlin.requests()).isEmpty();
        assertThat(hamburg.requests()).isEmpty();
        assertThat(output).contains(KNOWN_SOURCES).doesNotContainPattern(CONTEXT_STARTED);
    }

    @Test
    void givenAnUnknownSource_whenImportProcessRuns_thenExitCodeIsTwoNothingIsWrittenAndTheKnownSourcesAreLogged(
            CapturedOutput output) throws SQLException {
        WfsStubServer berlin = berlinWfs();
        WfsStubServer hamburg = hamburgWfs();

        int exitCode = runImport(berlin, hamburg, "--source=bremen");

        assertThat(exitCode).isEqualTo(2);
        assertThat(totalVersionCount()).as("data versions after a usage error").isZero();
        assertThat(berlin.requests()).isEmpty();
        assertThat(hamburg.requests()).isEmpty();
        assertThat(output).contains("bremen").contains(KNOWN_SOURCES).doesNotContainPattern(CONTEXT_STARTED);
    }

    @Test
    void givenTheSourceArgumentTwice_whenImportProcessRuns_thenExitCodeIsTwoAndNothingIsWritten(CapturedOutput output)
            throws SQLException {
        int exitCode = runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN, SOURCE_HAMBURG);

        assertThat(exitCode).isEqualTo(2);
        assertThat(totalVersionCount()).as("data versions after a usage error").isZero();
        assertThat(output).contains(KNOWN_SOURCES).doesNotContainPattern(CONTEXT_STARTED);
    }

    // --- #57 criterion 2: a failing lock acquisition ends with exit code 1 ---

    @Test
    void
            givenSourceBerlinAndAnUnreachableDatabase_whenImportProcessRuns_thenExitCodeIsOneTheFailureIsLoggedAndNoWfsIsCalled(
                    CapturedOutput output) {
        WfsStubServer berlin = berlinWfs();
        WfsStubServer hamburg = hamburgWfs();

        int exitCode = runImport(unreachableDatasourceArguments(), berlin, hamburg, SOURCE_BERLIN);

        assertThat(exitCode).isEqualTo(1);
        assertThat(output).contains("Import failed").contains(BERLIN_SOURCE_ID);
        assertThat(berlin.requests()).as("requests to the Berlin WFS").isEmpty();
        assertThat(hamburg.requests()).as("requests to the Hamburg WFS").isEmpty();
    }

    // --- #60: --list-sources prints the sources the refresh script starts ---

    @Test
    void givenListSources_whenImportProcessRuns_thenItPrintsExactlyTheTenSourcesExitsZeroAndStartsNoContext(
            CapturedOutput output) {
        int exitCode = ImportApplication.run(LIST_SOURCES);

        assertThat(exitCode).isZero();
        assertThat(output.getOut().lines().toList())
                .containsExactly(
                        "berlin",
                        "berlin-addresses",
                        "berlin-buildings",
                        "berlin-geothermal-permission",
                        "berlin-ground-source-yield",
                        "berlin-solar-potential",
                        "hamburg",
                        "hamburg-addresses",
                        "hamburg-heat-pump-potential",
                        "hamburg-heating-mix",
                        "hamburg-solar-potential")
                .containsExactlyElementsOf(ImportSourceNames.ALL);
        assertThat(output).doesNotContainPattern(CONTEXT_STARTED);
    }

    @Test
    void givenListSourcesAndSourceBerlin_whenImportProcessRuns_thenExitCodeIsTwoAndNothingIsImported(
            CapturedOutput output) throws SQLException {
        WfsStubServer berlin = berlinWfs();
        WfsStubServer hamburg = hamburgWfs();

        int exitCode = runImport(berlin, hamburg, LIST_SOURCES, SOURCE_BERLIN);

        assertThat(exitCode).isEqualTo(2);
        assertThat(totalVersionCount()).as("data versions after a usage error").isZero();
        assertThat(berlin.requests()).isEmpty();
        assertThat(hamburg.requests()).isEmpty();
        assertThat(output).doesNotContainPattern(CONTEXT_STARTED);
    }

    // --- #60 / US-106 criterion 1: a run with unchanged data activates an equal new version ---

    @Test
    void
            givenAnImportedBerlinVersion_whenTheImportRunsAgainWithUnchangedData_thenANewActiveVersionEqualsTheNowSupersededOne()
                    throws SQLException {
        assertRerunWithUnchangedDataActivatesAnEqualVersion(SOURCE_BERLIN, BERLIN_SOURCE_ID, 3, 15);
    }

    @Test
    void
            givenAnImportedHamburgVersion_whenTheImportRunsAgainWithUnchangedData_thenANewActiveVersionEqualsTheNowSupersededOne()
                    throws SQLException {
        assertRerunWithUnchangedDataActivatesAnEqualVersion(
                SOURCE_HAMBURG, HAMBURG_SOURCE_ID, HAMBURG_AREAS, HAMBURG_AREAS);
    }

    // --- #60 / US-106 criterion 2: a run with changed data activates the new state ---

    @Test
    void
            givenAnImportedBerlinVersion_whenOneCategoryChangesAndTheImportRuns_thenTheActiveVersionShowsTheNewValueTheRestUnchangedAndTodayAsDataDate()
                    throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        long previous = activeVersionId(BERLIN_SOURCE_ID);
        LocalDate before = LocalDate.now(BERLIN_ZONE);

        int exitCode = runImport(berlinWfsServing(BERLIN_LAYERS_ONE_CHANGED_CATEGORY), hamburgWfs(), SOURCE_BERLIN);

        LocalDate after = LocalDate.now(BERLIN_ZONE);
        assertThat(exitCode).isZero();
        long current = activeVersionId(BERLIN_SOURCE_ID);
        assertThat(current).isNotEqualTo(previous);
        assertThat(category2030OfPlannedExtension(previous)).isEqualTo("HEAT_NETWORK_POSSIBLE");
        assertThat(category2030OfPlannedExtension(current)).isEqualTo("DECENTRALISED");
        assertThat(withoutStatement2030OfPlannedExtension(statementsOf(current)))
                .as("all other statements")
                .hasSize(14)
                .isEqualTo(withoutStatement2030OfPlannedExtension(statementsOf(previous)));
        assertThat(areaKeysOf(current)).hasSize(3).isEqualTo(areaKeysOf(previous));
        assertThat(equalGeometryCount(previous, current)).isEqualTo(3);
        assertThat(dataDateOf(current)).isBetween(before, after);
        assertThat(dataDateKindOf(current)).isEqualTo("IMPORT_DATE");
    }

    // --- #60 / US-106 criterion 3: a failing source keeps its version, the other source is refreshed ---

    @Test
    void
            givenBothSourcesActive_whenBerlinAnswersHttp500AndHamburgRunsAfterIt_thenBerlinKeepsItsVersionAndHamburgHasANewOne()
                    throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_HAMBURG)).isZero();

        assertFailingBerlinKeepsItsVersionWhileHamburgIsRefreshed(
                wfsAnswering(request -> StubResponse.status(500, "")));
    }

    @Test
    void
            givenBothSourcesActive_whenBerlinReturnsAnImplausibleDropAndHamburgRunsAfterIt_thenBerlinKeepsItsVersionAndHamburgHasANewOne()
                    throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_HAMBURG)).isZero();

        assertFailingBerlinKeepsItsVersionWhileHamburgIsRefreshed(berlinWfsWithTwoAreas());
    }

    private void assertRerunWithUnchangedDataActivatesAnEqualVersion(
            String sourceArgument, String sourceId, int areas, int statements) throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), sourceArgument)).isZero();
        long previous = activeVersionId(sourceId);

        int exitCode = runImport(berlinWfs(), hamburgWfs(), sourceArgument);

        assertThat(exitCode).isZero();
        long current = activeVersionId(sourceId);
        assertThat(current).as("id of the new active version").isNotEqualTo(previous);
        assertThat(statusOf(previous)).isEqualTo("SUPERSEDED");
        assertThat(areaKeysOf(current)).hasSize(areas).isEqualTo(areaKeysOf(previous));
        assertThat(equalGeometryCount(previous, current))
                .as("areas with the same key and an equal geometry (ST_Equals)")
                .isEqualTo(areas);
        assertThat(statementsOf(current)).hasSize(statements).isEqualTo(statementsOf(previous));
    }

    /**
     * Runs Berlin against the given failing WFS, then Hamburg against its fixture WFS, and checks that only Hamburg
     * gets a new active version. The runs are sequential: two {@code SpringApplication.run} calls in one JVM
     * initialise the global logging system concurrently and fail intermittently ("Unable to find Spring
     * Environment in logger context"), so the plan's fallback applies; the Bats tests of
     * {@code scripts/refresh-all-sources.sh} prove the parallel start.
     */
    private void assertFailingBerlinKeepsItsVersionWhileHamburgIsRefreshed(WfsStubServer failingBerlin)
            throws SQLException {
        long berlinBefore = activeVersionId(BERLIN_SOURCE_ID);
        long hamburgBefore = activeVersionId(HAMBURG_SOURCE_ID);

        int berlinExitCode = runImport(failingBerlin, hamburgWfs(), SOURCE_BERLIN);
        int hamburgExitCode = runImport(berlinWfs(), hamburgWfs(), SOURCE_HAMBURG);

        assertThat(berlinExitCode).as("exit code of the Berlin run").isEqualTo(1);
        assertThat(hamburgExitCode).as("exit code of the Hamburg run").isZero();
        assertThat(activeVersionId(BERLIN_SOURCE_ID)).isEqualTo(berlinBefore);
        assertThat(activeVersionCount(BERLIN_SOURCE_ID)).isEqualTo(1);
        assertThat(activeAreaCount(BERLIN_SOURCE_ID)).isEqualTo(3);
        assertThat(activeVersionId(HAMBURG_SOURCE_ID)).isNotEqualTo(hamburgBefore);
        assertThat(activeVersionCount(HAMBURG_SOURCE_ID)).isEqualTo(1);
        assertThat(activeAreaCount(HAMBURG_SOURCE_ID)).isEqualTo(HAMBURG_AREAS);
    }

    // --- #69: the Berlin address index is its own source berlin-addresses ---

    @Test
    void
            givenReachableAddressWfs_whenImportRunsWithSourceBerlinAddresses_thenExitCodeIsZeroAndAllAddressesAreInTheActiveVersion()
                    throws SQLException {
        WfsStubServer berlin = berlinWfs();

        int exitCode = runAddressImport(berlin, addressWfs(addressPages(threeAddressMembers())));

        assertThat(exitCode).isZero();
        assertThat(activeVersionCount(BERLIN_ADDRESSES_SOURCE_ID)).isEqualTo(1);
        assertThat(stringRows(
                        "SELECT concat_ws('|', a.source_key, a.street, a.house_number,"
                                + " coalesce(a.house_number_suffix, ''), a.postcode, a.district, a.borough)"
                                + " FROM address a JOIN data_version v ON v.id = a.data_version_id"
                                + " WHERE v.status = 'ACTIVE' AND v.id = ? ORDER BY 1",
                        activeVersionId(BERLIN_ADDRESSES_SOURCE_ID)))
                .containsExactly(
                        "0000000001|Werderstraße|20||13587|Hakenfelde|Spandau",
                        "0000000002|Werderstraße|20|A|13587|Hakenfelde|Spandau",
                        "0000144008|Rathausstraße|15||10178|Mitte|Mitte");
        assertThat(singleLong(
                        "SELECT count(*) FROM address a JOIN data_version v ON v.id = a.data_version_id"
                                + " WHERE v.source_id = ? AND v.status = 'ACTIVE' AND ST_SRID(a.geom) = 4326"
                                + " AND GeometryType(a.geom) = 'POINT' AND a.search_text <> ''",
                        BERLIN_ADDRESSES_SOURCE_ID))
                .as("addresses with a point in EPSG:4326 and a search text")
                .isEqualTo(3);
        assertThat(berlin.requests())
                .as("requests to the Berlin heat planning WFS")
                .isEmpty();
        assertThat(totalVersionCount()).as("data versions of all sources").isEqualTo(1);
    }

    @Test
    void givenSourceBerlinAddresses_whenImportProcessRuns_thenTheActiveVersionHoldsTheDsBer02License()
            throws SQLException {
        int exitCode = runAddressImport(berlinWfs(), addressWfs(addressPages(threeAddressMembers())));

        assertThat(exitCode).isZero();
        License license = BerlinAddressSource.DESCRIPTION.license();
        assertThat(stringRows(
                        "SELECT concat_ws('|', license_id, license_url, coalesce(attribution_text, '-'), data_date_kind)"
                                + " FROM data_version WHERE id = ?",
                        activeVersionId(BERLIN_ADDRESSES_SOURCE_ID)))
                .containsExactly(license.id() + "|" + license.url() + "|-|IMPORT_DATE");
    }

    @Test
    void givenAnActiveAddressVersion_whenTheAddressImportRunsAgain_thenTheNewVersionIsActiveAndTheOldOneSuperseded()
            throws SQLException {
        assertThat(runAddressImport(berlinWfs(), addressWfs(addressPages(threeAddressMembers()))))
                .isZero();
        long previous = activeVersionId(BERLIN_ADDRESSES_SOURCE_ID);

        int exitCode = runAddressImport(berlinWfs(), addressWfs(addressPages(threeAddressMembers())));

        assertThat(exitCode).isZero();
        assertThat(activeVersionId(BERLIN_ADDRESSES_SOURCE_ID)).isNotEqualTo(previous);
        assertThat(statusOf(previous)).isEqualTo("SUPERSEDED");
    }

    @Test
    void givenNoMaxAreaDropConfigured_whenTheContextStarts_thenBerlinAddressesUsesTheDefaultOf20Percent() {
        try (ConfigurableApplicationContext context = startContext()) {
            ImportPlausibilityProperties properties = context.getBean(ImportPlausibilityProperties.class);

            assertThat(properties.maxAreaDropPercent()).containsEntry("berlin-addresses", MaxAreaDrop.DEFAULT_PERCENT);
        }
    }

    @Test
    void givenAnAddressImportWithAnAnomaly_whenItRuns_thenTheLogContainsNoStreetNameOrStreetWithHouseNumber(
            CapturedOutput output) {
        List<String> members = new ArrayList<>(threeAddressMembers());
        members.set(
                2,
                BerlinAddressWfsFixtures.replaceOnce(
                        members.get(2), "      <adressen_rbs:postleit>10178</adressen_rbs:postleit>\n", ""));

        int exitCode = runAddressImport(berlinWfs(), addressWfs(addressPages(members)));

        assertThat(exitCode).isZero();
        assertThat(output).contains("2 addresses");
        assertThat(output.getAll()).doesNotContain(ADDRESS_TEXTS.toArray(String[]::new));
    }

    @Test
    void givenTheAddressWfsAnswersHttp500_whenTheAddressImportRuns_thenExitCodeIsOneAndTheLogContainsNoAddress(
            CapturedOutput output) throws SQLException {
        int exitCode = runAddressImport(berlinWfs(), wfsAnswering(request -> StubResponse.status(500, "")));

        assertThat(exitCode).isEqualTo(1);
        assertThat(activeVersionCount(BERLIN_ADDRESSES_SOURCE_ID)).isZero();
        assertThat(output).contains("Import failed").contains(BERLIN_ADDRESSES_SOURCE_ID);
        assertThat(output.getAll()).doesNotContain(ADDRESS_TEXTS.toArray(String[]::new));
    }

    // --- #70: the Hamburg address index is its own source hamburg-addresses ---

    @Test
    void
            givenReachableHamburgAddressWfs_whenImportRunsWithSourceHamburgAddresses_thenExitCodeIsZeroAndAllAddressesAreInTheActiveVersion()
                    throws SQLException {
        WfsStubServer hamburg = hamburgWfs();

        int exitCode = runHamburgAddressImport(hamburg, hamburgAddressWfs(fiveHamburgAddressMembers()));

        assertThat(exitCode).isZero();
        assertThat(activeVersionCount(HAMBURG_ADDRESSES_SOURCE_ID)).isEqualTo(1);
        assertThat(stringRows(
                        "SELECT concat_ws('|', a.city, a.source_key, a.street, a.house_number,"
                                + " coalesce(a.house_number_suffix, ''), a.postcode, a.district, a.borough)"
                                + " FROM address a WHERE a.data_version_id = ?",
                        activeVersionId(HAMBURG_ADDRESSES_SOURCE_ID)))
                .containsExactlyInAnyOrder(
                        "HAMBURG|02;1;01;102;0102;R0530;1|Rathausmarkt|1||20095|Hamburg-Altstadt|Hamburg-Mitte",
                        "HAMBURG|02;1;01;102;0102;R0530;1;a bahnhof|Rathausmarkt|1|A BAHNHOF|20095|Hamburg-Altstadt"
                                + "|Hamburg-Mitte",
                        "HAMBURG|02;2;04;213;0213;A0050;44;hth|Abbestraße|44|HTH|22765|Ottensen|Altona",
                        "HAMBURG|02;3;05;317;0317;G0300;74;a|Gazellenkamp|74|A|22529|Lokstedt|Eimsbüttel",
                        "HAMBURG|02;6;09;610;0610;A0790;33|Allermöher Deich|33||21037|Allermöhe|Bergedorf");
        assertThat(singleLong(
                        "SELECT count(*) FROM address a JOIN data_version v ON v.id = a.data_version_id"
                                + " WHERE v.source_id = ? AND v.status = 'ACTIVE' AND ST_SRID(a.geom) = 4326"
                                + " AND GeometryType(a.geom) = 'POINT' AND a.search_text <> ''"
                                + " AND ST_X(a.geom) BETWEEN 9.7 AND 10.4 AND ST_Y(a.geom) BETWEEN 53.3 AND 53.8",
                        HAMBURG_ADDRESSES_SOURCE_ID))
                .as("addresses with a point in EPSG:4326 inside Hamburg and a search text")
                .isEqualTo(5);
        assertThat(hamburg.requests())
                .as("requests to the Hamburg target scenario WFS")
                .isEmpty();
        assertThat(totalVersionCount()).as("data versions of all sources").isEqualTo(1);
    }

    @Test
    void givenSourceHamburgAddresses_whenImportProcessRuns_thenTheActiveVersionHoldsTheDlDeByLicenseAndTheAttribution()
            throws SQLException {
        int exitCode = runHamburgAddressImport(hamburgWfs(), hamburgAddressWfs(fiveHamburgAddressMembers()));

        assertThat(exitCode).isZero();
        assertThat(stringRows(
                        "SELECT concat_ws('|', license_id, license_name, license_url, attribution_text, data_date_kind)"
                                + " FROM data_version WHERE id = ?",
                        activeVersionId(HAMBURG_ADDRESSES_SOURCE_ID)))
                .containsExactly("dl-de/by-2-0|Datenlizenz Deutschland – Namensnennung – Version 2.0"
                        + "|https://www.govdata.de/dl-de/by-2-0"
                        + "|Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung|IMPORT_DATE");
    }

    @Test
    void givenNoMaxAreaDropConfigured_whenTheContextStarts_thenHamburgAddressesUsesTheDefaultOf20Percent() {
        try (ConfigurableApplicationContext context = startContext()) {
            ImportPlausibilityProperties properties = context.getBean(ImportPlausibilityProperties.class);

            assertThat(properties.maxAreaDropPercent())
                    .containsEntry(ImportSourceNames.HAMBURG_ADDRESSES, MaxAreaDrop.DEFAULT_PERCENT)
                    .containsEntry("hamburg-addresses", 20);
        }
    }

    @Test
    void givenAnActiveHamburgVersion_whenHamburgAddressesRuns_thenTheHamburgVersionIsUntouchedAndItsWfsIsNotCalled()
            throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_HAMBURG)).isZero();
        long hamburgVersionId = activeVersionId(HAMBURG_SOURCE_ID);
        WfsStubServer hamburg = hamburgWfs();

        int exitCode = runHamburgAddressImport(hamburg, hamburgAddressWfs(fiveHamburgAddressMembers()));

        assertThat(exitCode).isZero();
        assertThat(hamburg.requests())
                .as("requests to the Hamburg target scenario WFS")
                .isEmpty();
        assertThat(activeVersionId(HAMBURG_SOURCE_ID)).isEqualTo(hamburgVersionId);
        assertThat(versionCount(HAMBURG_SOURCE_ID)).isEqualTo(1);
        assertThat(activeAreaCount(HAMBURG_SOURCE_ID)).isEqualTo(HAMBURG_AREAS);
        assertThat(activeVersionCount(HAMBURG_ADDRESSES_SOURCE_ID)).isEqualTo(1);
    }

    @Test
    void givenAnActiveHamburgAddressVersion_whenHamburgRuns_thenTheAddressVersionIsUntouchedAndItsWfsIsNotCalled()
            throws SQLException {
        assertThat(runHamburgAddressImport(hamburgWfs(), hamburgAddressWfs(fiveHamburgAddressMembers())))
                .isZero();
        long addressVersionId = activeVersionId(HAMBURG_ADDRESSES_SOURCE_ID);
        WfsStubServer addresses = hamburgAddressWfs(fiveHamburgAddressMembers());

        List<String> arguments = new ArrayList<>(hamburgAddressArguments(addresses));
        arguments.add(SOURCE_HAMBURG);

        int exitCode = runImport(berlinWfs(), hamburgWfs(), arguments.toArray(String[]::new));

        assertThat(exitCode).isZero();
        assertThat(addresses.requests())
                .as("requests to the Hamburg address WFS")
                .isEmpty();
        assertThat(activeVersionId(HAMBURG_ADDRESSES_SOURCE_ID)).isEqualTo(addressVersionId);
        assertThat(versionCount(HAMBURG_ADDRESSES_SOURCE_ID)).isEqualTo(1);
        assertThat(activeVersionCount(HAMBURG_SOURCE_ID)).isEqualTo(1);
    }

    @Test
    void
            givenAnActiveHamburgAddressVersion_whenTheAddressWfsAnswersHttp500_thenExitCodeIsOneThePreviousVersionStaysAndTheLogContainsNoAddress(
                    CapturedOutput output) throws SQLException {
        assertThat(runHamburgAddressImport(hamburgWfs(), hamburgAddressWfs(fiveHamburgAddressMembers())))
                .isZero();
        long previous = activeVersionId(HAMBURG_ADDRESSES_SOURCE_ID);
        WfsStubServer failing = wfsAnswering(request -> HamburgAddressWfsFixtures.isAddressRequest(request)
                ? StubResponse.status(500, "")
                : HamburgAddressWfsFixtures.responder(fiveHamburgAddressMembers())
                        .apply(request));

        int exitCode = runHamburgAddressImport(hamburgWfs(), failing);

        assertThat(exitCode).isEqualTo(1);
        assertThat(activeVersionId(HAMBURG_ADDRESSES_SOURCE_ID)).isEqualTo(previous);
        assertThat(activeVersionCount(HAMBURG_ADDRESSES_SOURCE_ID)).isEqualTo(1);
        assertThat(output).contains("Import failed").contains(HAMBURG_ADDRESSES_SOURCE_ID);
        assertThat(output.getAll()).doesNotContain(HAMBURG_ADDRESS_TEXTS.toArray(String[]::new));
    }

    @Test
    void
            givenAnActiveHamburgAddressVersion_whenTheBoroughRequestFails_thenExitCodeIsOneThePreviousVersionStaysAndNoAddressIsDownloaded()
                    throws SQLException {
        assertThat(runHamburgAddressImport(hamburgWfs(), hamburgAddressWfs(fiveHamburgAddressMembers())))
                .isZero();
        long previous = activeVersionId(HAMBURG_ADDRESSES_SOURCE_ID);
        WfsStubServer failingBoroughs = wfsAnswering(request -> HamburgAddressWfsFixtures.isBoroughRequest(request)
                ? StubResponse.status(500, "")
                : HamburgAddressWfsFixtures.responder(fiveHamburgAddressMembers())
                        .apply(request));

        int exitCode = runHamburgAddressImport(hamburgWfs(), failingBoroughs);

        assertThat(exitCode).isEqualTo(1);
        assertThat(activeVersionId(HAMBURG_ADDRESSES_SOURCE_ID)).isEqualTo(previous);
        assertThat(activeVersionCount(HAMBURG_ADDRESSES_SOURCE_ID)).isEqualTo(1);
        assertThat(failingBoroughs.requests()).noneMatch(HamburgAddressWfsFixtures::isAddressRequest);
    }

    @Test
    void givenAHamburgAddressImportWithAnAnomaly_whenItRuns_thenTheLogCountsItButContainsNoAddress(
            CapturedOutput output) {
        List<String> members = new ArrayList<>(fiveHamburgAddressMembers());
        members.add(HamburgAddressWfsFixtures.member(HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_0_PAV_2A));

        int exitCode = runHamburgAddressImport(hamburgWfs(), hamburgAddressWfs(members));

        assertThat(exitCode).isZero();
        assertThat(output).contains("5 addresses").contains("hausnummer=1");
        assertThat(output.getAll()).doesNotContain(HAMBURG_ADDRESS_TEXTS.toArray(String[]::new));
    }

    @Test
    void givenNoHamburgAddressProperties_whenTheContextStarts_thenTheyHaveTheDefaultsOfThePlan() {
        try (ConfigurableApplicationContext context = startContext()) {
            HamburgAddressWfsProperties properties = context.getBean(HamburgAddressWfsProperties.class);

            assertThat(properties.baseUrl()).isEqualTo(URI.create("https://geodienste.hamburg.de/HH_WFS_DOG"));
            assertThat(properties.timeout()).isEqualTo(Duration.ofMinutes(20));
            assertThat(properties.downloadDirectory()).isEqualTo(Path.of(System.getProperty("java.io.tmpdir")));
            assertThat(properties.batchSize()).isEqualTo(5000);
        }
    }

    // --- #102 / US-301: the Hamburg heat pump potential is its own source hamburg-heat-pump-potential ---

    @Test
    void
            givenReachableHeatPumpWfs_whenImportRunsWithSourceHamburgHeatPumpPotential_thenAllAreasOfBothLayersAreInTheActiveVersion(
                    CapturedOutput output) throws SQLException {
        WfsStubServer hamburg = hamburgWfs();

        int exitCode = runHeatPumpImport(hamburg, wfsAnswering(HeatPumpPotentialResponses.responder()));

        assertThat(exitCode).isZero();
        long versionId = activeVersionId(HAMBURG_HEAT_PUMP_POTENTIAL_SOURCE_ID);
        assertThat(heatPumpAreasOf(versionId)).isEqualTo(HeatPumpPotentialResponses.EXPECTED_AREAS);
        assertThat(singleString(
                        "SELECT count(*)::text FROM building_check_area WHERE data_version_id = ?"
                                + " AND ST_SRID(geom) = 4326 AND GeometryType(geom) = 'MULTIPOLYGON' AND ST_IsValid(geom)"
                                + " AND ST_X(ST_Centroid(geom)) BETWEEN 9.7 AND 10.4"
                                + " AND ST_Y(ST_Centroid(geom)) BETWEEN 53.3 AND 53.8",
                        versionId))
                .as("valid multipolygons in EPSG:4326 inside Hamburg")
                .isEqualTo("6");
        assertThat(output)
                .contains("areas {HEAT_PUMP_GROUND_SOURCE=3, HEAT_PUMP_AIR_SOURCE=3}")
                .contains("missing values {HEAT_PUMP_GROUND_SOURCE=1, HEAT_PUMP_AIR_SOURCE=0}");
        assertThat(hamburg.requests())
                .as("requests to the Hamburg target scenario WFS")
                .isEmpty();
        assertThat(totalVersionCount()).as("data versions of all sources").isEqualTo(1);
    }

    @Test
    void givenSourceHamburgHeatPumpPotential_whenImportRuns_thenTheVersionHoldsDataSetLicenseAttributionAndImportDate()
            throws SQLException {
        LocalDate before = LocalDate.now(BERLIN_ZONE);

        int exitCode = runHeatPumpImport(hamburgWfs(), wfsAnswering(HeatPumpPotentialResponses.responder()));

        LocalDate after = LocalDate.now(BERLIN_ZONE);
        assertThat(exitCode).isZero();
        long versionId = activeVersionId(HAMBURG_HEAT_PUMP_POTENTIAL_SOURCE_ID);
        assertThat(singleString(
                        "SELECT concat_ws('|', data_set, license_id, license_name, license_url, attribution_text,"
                                + " data_date_kind) FROM data_version WHERE id = ?",
                        versionId))
                .isEqualTo("HEAT_PUMP_POTENTIAL|dl-de/by-2-0|Datenlizenz Deutschland – Namensnennung – Version 2.0"
                        + "|https://www.govdata.de/dl-de/by-2-0"
                        + "|Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft"
                        + "|IMPORT_DATE");
        assertThat(dataDateOf(versionId)).isBetween(before, after);
    }

    @Test
    void givenAnActiveHeatPumpVersion_whenTheImportRunsAgain_thenTheNewVersionIsActiveAndTheOldOneSuperseded()
            throws SQLException {
        assertThat(runHeatPumpImport(hamburgWfs(), wfsAnswering(HeatPumpPotentialResponses.responder())))
                .isZero();
        long previous = activeVersionId(HAMBURG_HEAT_PUMP_POTENTIAL_SOURCE_ID);

        int exitCode = runHeatPumpImport(hamburgWfs(), wfsAnswering(HeatPumpPotentialResponses.responder()));

        assertThat(exitCode).isZero();
        long current = activeVersionId(HAMBURG_HEAT_PUMP_POTENTIAL_SOURCE_ID);
        assertThat(current).isNotEqualTo(previous);
        assertThat(statusOf(previous)).isEqualTo("SUPERSEDED");
        assertThat(heatPumpAreasOf(current)).isEqualTo(HeatPumpPotentialResponses.EXPECTED_AREAS);
    }

    @Test
    void
            givenAnActiveHeatPumpVersion_whenTheAirSourceLayerAnswersHttp500_thenExitCodeIsOneAndThePreviousVersionStaysActive(
                    CapturedOutput output) throws SQLException {
        assertThat(runHeatPumpImport(hamburgWfs(), wfsAnswering(HeatPumpPotentialResponses.responder())))
                .isZero();
        long previous = activeVersionId(HAMBURG_HEAT_PUMP_POTENTIAL_SOURCE_ID);

        int exitCode = runHeatPumpImport(
                hamburgWfs(), wfsAnswering(HeatPumpPotentialResponses.responderWithFailingAirSourceLayer()));

        assertThat(exitCode).isEqualTo(1);
        assertThat(output).contains("Import failed").contains(HAMBURG_HEAT_PUMP_POTENTIAL_SOURCE_ID);
        assertThat(activeVersionId(HAMBURG_HEAT_PUMP_POTENTIAL_SOURCE_ID)).isEqualTo(previous);
        assertThat(versionCount(HAMBURG_HEAT_PUMP_POTENTIAL_SOURCE_ID))
                .as("data versions after the failed run (the active one and the failed one, #146)")
                .isEqualTo(2);
        assertThat(heatPumpAreasOf(failedVersionId(HAMBURG_HEAT_PUMP_POTENTIAL_SOURCE_ID)))
                .as("areas in the failed version, as nothing is handed over if a layer fails")
                .isEmpty();
        assertThat(heatPumpAreasOf(previous)).isEqualTo(HeatPumpPotentialResponses.EXPECTED_AREAS);
    }

    @Test
    void givenNoHeatPumpProperties_whenTheContextStarts_thenTheyHaveTheDefaultsOfThePlan() {
        try (ConfigurableApplicationContext context = startContext()) {
            HamburgHeatPumpPotentialWfsProperties properties =
                    context.getBean(HamburgHeatPumpPotentialWfsProperties.class);

            assertThat(properties.baseUrl())
                    .isEqualTo(URI.create("https://geodienste.hamburg.de/wfs_waermepumpenpotenzial"));
            assertThat(properties.timeout()).isEqualTo(Duration.ofMinutes(5));
            assertThat(properties.downloadDirectory()).isEqualTo(Path.of(System.getProperty("java.io.tmpdir")));
            assertThat(context.getBean(ImportPlausibilityProperties.class).maxAreaDropPercent())
                    .containsEntry("hamburg-heat-pump-potential", 20);
        }
    }

    // --- #103 / US-302: Berlin building type and age are their own source berlin-buildings ---

    @Test
    void givenReachableBuildingLayers_whenImportRunsWithSourceBerlinBuildings_thenAllBlocksOfBothAreInTheActiveVersion(
            CapturedOutput output) throws SQLException {
        WfsStubServer berlin = berlinWfs();
        WfsStubServer buildings = wfsAnswering(BuildingResponses.responder());

        int exitCode = runBuildingImport(berlin, buildings);

        assertThat(exitCode).isZero();
        long versionId = activeVersionId(BERLIN_SOURCE_ID, BUILDINGS);
        assertThat(buildingAreasOf(versionId)).isEqualTo(BuildingResponses.EXPECTED_AREAS);
        assertThat(singleString(
                        "SELECT count(*)::text FROM building_check_area WHERE data_version_id = ?"
                                + " AND ST_SRID(geom) = 4326 AND GeometryType(geom) = 'MULTIPOLYGON' AND ST_IsValid(geom)"
                                + " AND ST_X(ST_Centroid(geom)) BETWEEN 13.0 AND 13.8"
                                + " AND ST_Y(ST_Centroid(geom)) BETWEEN 52.3 AND 52.7",
                        versionId))
                .as("valid multipolygons in EPSG:4326 inside Berlin")
                .isEqualTo("7");
        assertThat(output)
                .contains("areas {BUILDING_TYPE=3, BUILDING_AGE=4}")
                .contains("missing values {BUILDING_TYPE=1, BUILDING_AGE=1}");
        assertThat(berlin.requests())
                .as("requests to the Berlin heat supply WFS")
                .isEmpty();
        assertThat(totalVersionCount()).as("data versions of all sources").isEqualTo(1);
    }

    @Test
    void givenSourceBerlinBuildings_whenImportRuns_thenBothLayersAreRequestedInBlockOrderWithTheConfiguredPageSize() {
        WfsStubServer buildings = wfsAnswering(BuildingResponses.responder());

        int exitCode = runBuildingImport(berlinWfs(), buildings);

        assertThat(exitCode).isZero();
        assertThat(buildings.requests())
                .extracting(request -> request.parameter("TYPENAMES"))
                .containsOnly(
                        BerlinBuildingWfsFixtures.TYPE_NAME_BUILDING_TYPE,
                        BerlinBuildingWfsFixtures.TYPE_NAME_BUILDING_AGE);
        assertThat(buildings.requests()).allSatisfy(request -> {
            assertThat(request.parameter("SORTBY")).isEqualTo("blocknr ASC");
            assertThat(request.parameter("COUNT")).isEqualTo(String.valueOf(BUILDINGS_PAGE_SIZE));
        });
    }

    @Test
    void givenSourceBerlinBuildings_whenImportRuns_thenTheVersionHoldsDataSetLicenseAttributionAndImportDate()
            throws SQLException {
        LocalDate before = LocalDate.now(BERLIN_ZONE);

        int exitCode = runBuildingImport(berlinWfs(), wfsAnswering(BuildingResponses.responder()));

        LocalDate after = LocalDate.now(BERLIN_ZONE);
        assertThat(exitCode).isZero();
        long versionId = activeVersionId(BERLIN_SOURCE_ID, BUILDINGS);
        assertThat(singleString(
                        "SELECT concat_ws('|', data_set, license_id, license_name, license_url,"
                                + " coalesce(attribution_text, '-'), data_date_kind) FROM data_version WHERE id = ?",
                        versionId))
                .isEqualTo("BUILDINGS|cc-by/4.0|Creative Commons Namensnennung 4.0 International Public License"
                        + "|https://creativecommons.org/licenses/by/4.0/legalcode.de|" + BERLIN_HEAT_PLAN_ATTRIBUTION
                        + "|IMPORT_DATE");
        assertThat(dataDateOf(versionId)).isBetween(before, after);
    }

    @Test
    void givenAnActiveBerlinHeatSupplyVersion_whenTheBuildingImportRuns_thenBothVersionsOfTheSourceAreActive()
            throws SQLException {
        assertThat(runImport(berlinWfs(), hamburgWfs(), SOURCE_BERLIN)).isZero();
        long heatSupplyVersionId = activeVersionId(BERLIN_SOURCE_ID, HEAT_SUPPLY_AREAS);
        List<String> heatSupplyStatements = statementsOf(heatSupplyVersionId);

        int exitCode = runBuildingImport(berlinWfs(), wfsAnswering(BuildingResponses.responder()));

        assertThat(exitCode).isZero();
        assertThat(activeVersionId(BERLIN_SOURCE_ID, HEAT_SUPPLY_AREAS)).isEqualTo(heatSupplyVersionId);
        assertThat(statementsOf(heatSupplyVersionId)).hasSize(15).isEqualTo(heatSupplyStatements);
        long buildingsVersionId = activeVersionId(BERLIN_SOURCE_ID, BUILDINGS);
        assertThat(buildingAreasOf(buildingsVersionId)).isEqualTo(BuildingResponses.EXPECTED_AREAS);
        assertThat(versionsOf(BERLIN_SOURCE_ID))
                .containsExactly(heatSupplyVersionId + ":ACTIVE", buildingsVersionId + ":ACTIVE");
    }

    @Test
    void givenAnActiveBuildingsVersion_whenTheImportRunsAgain_thenTheNewVersionIsActiveAndTheOldOneSuperseded()
            throws SQLException {
        assertThat(runBuildingImport(berlinWfs(), wfsAnswering(BuildingResponses.responder())))
                .isZero();
        long previous = activeVersionId(BERLIN_SOURCE_ID, BUILDINGS);

        int exitCode = runBuildingImport(berlinWfs(), wfsAnswering(BuildingResponses.responder()));

        assertThat(exitCode).isZero();
        long current = activeVersionId(BERLIN_SOURCE_ID, BUILDINGS);
        assertThat(current).isNotEqualTo(previous);
        assertThat(statusOf(previous)).isEqualTo("SUPERSEDED");
        assertThat(buildingAreasOf(current)).isEqualTo(BuildingResponses.EXPECTED_AREAS);
    }

    @Test
    void givenAnActiveBuildingsVersion_whenTheAgeLayerAnswersHttp500_thenExitCodeIsOneAndThePreviousVersionStaysActive(
            CapturedOutput output) throws SQLException {
        assertThat(runBuildingImport(berlinWfs(), wfsAnswering(BuildingResponses.responder())))
                .isZero();
        long previous = activeVersionId(BERLIN_SOURCE_ID, BUILDINGS);

        int exitCode = runBuildingImport(berlinWfs(), wfsAnswering(BuildingResponses.responderWithFailingAgeLayer()));

        assertThat(exitCode).isEqualTo(1);
        assertThat(output).contains("Import failed").contains(BERLIN_SOURCE_ID + " (" + BUILDINGS + ")");
        assertThat(activeVersionId(BERLIN_SOURCE_ID, BUILDINGS)).isEqualTo(previous);
        assertThat(versionCount(BERLIN_SOURCE_ID))
                .as("data versions after the failed run (the active one and the failed one, #146)")
                .isEqualTo(2);
        assertThat(buildingAreasOf(failedVersionId(BERLIN_SOURCE_ID)))
                .as("areas in the failed version, as nothing is handed over if a layer fails")
                .isEmpty();
        assertThat(buildingAreasOf(previous)).isEqualTo(BuildingResponses.EXPECTED_AREAS);
    }

    @Test
    void givenNoBuildingProperties_whenTheContextStarts_thenTheyHaveTheDefaultsOfThePlan() {
        try (ConfigurableApplicationContext context = startContext()) {
            BerlinBuildingWfsProperties properties = context.getBean(BerlinBuildingWfsProperties.class);

            assertThat(properties.baseUrl()).isEqualTo(URI.create("https://gdi.berlin.de/services/wfs/waermeplanung"));
            assertThat(properties.pageSize()).isEqualTo(5000);
            assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(60));
            assertThat(context.getBean(ImportPlausibilityProperties.class).maxAreaDropPercent())
                    .containsEntry("berlin-buildings", 20);
        }
    }

    // --- #113 / US-305: the Berlin geothermal permission is its own source berlin-geothermal-permission ---

    @Test
    void
            givenReachableGeothermalLayer_whenImportRunsWithSourceBerlinGeothermalPermission_thenAllAreasAreInTheActiveVersion(
                    CapturedOutput output) throws SQLException {
        WfsStubServer berlin = berlinWfs();
        WfsStubServer geothermal = wfsAnswering(GeothermalPermissionResponses.responder());

        int exitCode = runGeothermalImport(berlin, geothermal);

        assertThat(exitCode).isZero();
        long versionId = activeVersionId(GEOTHERMAL_SOURCE_ID);
        assertThat(geothermalAreasOf(versionId)).isEqualTo(GeothermalPermissionResponses.EXPECTED_AREAS);
        assertThat(singleString(
                        "SELECT count(*)::text FROM building_check_area WHERE data_version_id = ?"
                                + " AND ST_SRID(geom) = 4326 AND GeometryType(geom) = 'MULTIPOLYGON' AND ST_IsValid(geom)"
                                + " AND ST_X(ST_Centroid(geom)) BETWEEN 13.0 AND 13.8"
                                + " AND ST_Y(ST_Centroid(geom)) BETWEEN 52.3 AND 52.7",
                        versionId))
                .as("valid multipolygons in EPSG:4326 inside Berlin")
                .isEqualTo("8");
        assertThat(output)
                .contains("areas {GEOTHERMAL_PERMISSION=8}")
                .contains("missing values {GEOTHERMAL_PERMISSION=2}")
                .contains("unknown source values [" + GeothermalPermissionResponses.UNLISTED_VALUE + "]")
                .contains("anomalies {typ=2}");
        assertThat(berlin.requests())
                .as("requests to the Berlin heat supply WFS")
                .isEmpty();
        assertThat(totalVersionCount()).as("data versions of all sources").isEqualTo(1);
    }

    @Test
    void givenSourceBerlinGeothermalPermission_whenImportRuns_thenTheLayerIsRequestedByIdWithTheConfiguredPageSize() {
        WfsStubServer geothermal = wfsAnswering(GeothermalPermissionResponses.responder());

        int exitCode = runGeothermalImport(berlinWfs(), geothermal);

        assertThat(exitCode).isZero();
        assertThat(geothermal.requests()).hasSize(4).allSatisfy(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo(BerlinGeothermalPermissionWfsFixtures.TYPE_NAME);
            assertThat(request.parameter("SORTBY")).isEqualTo("id ASC");
            assertThat(request.parameter("COUNT")).isEqualTo(String.valueOf(GEOTHERMAL_PAGE_SIZE));
        });
    }

    @Test
    void
            givenSourceBerlinGeothermalPermission_whenImportRuns_thenTheVersionHoldsDataSetLicenseAttributionAndImportDate()
                    throws SQLException {
        LocalDate before = LocalDate.now(BERLIN_ZONE);

        int exitCode = runGeothermalImport(berlinWfs(), wfsAnswering(GeothermalPermissionResponses.responder()));

        LocalDate after = LocalDate.now(BERLIN_ZONE);
        assertThat(exitCode).isZero();
        long versionId = activeVersionId(GEOTHERMAL_SOURCE_ID);
        assertThat(singleString(
                        "SELECT concat_ws('|', data_set, license_id, license_name, license_url,"
                                + " coalesce(attribution_text, '-'), data_date_kind) FROM data_version WHERE id = ?",
                        versionId))
                .isEqualTo("GEOTHERMAL_PERMISSION|dl-de/zero-2-0|Datenlizenz Deutschland – Zero – Version 2.0"
                        + "|https://www.govdata.de/dl-de/zero-2-0|Geoportal Berlin / Bohrtiefen der oberflächennahen"
                        + " Geothermie und Informationen zum wasserbehördlichen Vollzug|IMPORT_DATE");
        assertThat(dataDateOf(versionId)).isBetween(before, after);
    }

    @Test
    void givenAnActiveGeothermalVersion_whenTheImportRunsAgain_thenTheNewVersionIsActiveAndTheOldOneSuperseded()
            throws SQLException {
        assertThat(runGeothermalImport(berlinWfs(), wfsAnswering(GeothermalPermissionResponses.responder())))
                .isZero();
        long previous = activeVersionId(GEOTHERMAL_SOURCE_ID);

        int exitCode = runGeothermalImport(berlinWfs(), wfsAnswering(GeothermalPermissionResponses.responder()));

        assertThat(exitCode).isZero();
        long current = activeVersionId(GEOTHERMAL_SOURCE_ID);
        assertThat(current).isNotEqualTo(previous);
        assertThat(statusOf(previous)).isEqualTo("SUPERSEDED");
        assertThat(geothermalAreasOf(current)).isEqualTo(GeothermalPermissionResponses.EXPECTED_AREAS);
    }

    @Test
    void
            givenAnActiveGeothermalVersion_whenTheSecondPageAnswersHttp500_thenExitCodeIsOneAndThePreviousVersionStaysActive(
                    CapturedOutput output) throws SQLException {
        assertThat(runGeothermalImport(berlinWfs(), wfsAnswering(GeothermalPermissionResponses.responder())))
                .isZero();
        long previous = activeVersionId(GEOTHERMAL_SOURCE_ID);

        int exitCode = runGeothermalImport(
                berlinWfs(), wfsAnswering(GeothermalPermissionResponses.responderWithFailingSecondPage()));

        assertThat(exitCode).isEqualTo(1);
        assertThat(output).contains("Import failed").contains(GEOTHERMAL_SOURCE_ID);
        assertThat(activeVersionId(GEOTHERMAL_SOURCE_ID)).isEqualTo(previous);
        assertThat(versionCount(GEOTHERMAL_SOURCE_ID))
                .as("data versions after the failed run (the active one and the failed one without areas)")
                .isEqualTo(2);
        assertThat(geothermalAreasOf(failedVersionId(GEOTHERMAL_SOURCE_ID))).isEmpty();
        assertThat(geothermalAreasOf(previous)).isEqualTo(GeothermalPermissionResponses.EXPECTED_AREAS);
    }

    /** Six of eight areas are a drop of 25 %, more than the default limit of 20 %. */
    @Test
    void
            givenAnActiveGeothermalVersion_whenTheWfsReturnsAnImplausibleDrop_thenExitCodeIsOneAndTheOldVersionStaysActive()
                    throws SQLException {
        assertThat(runGeothermalImport(berlinWfs(), wfsAnswering(GeothermalPermissionResponses.responder())))
                .isZero();
        long previous = activeVersionId(GEOTHERMAL_SOURCE_ID);

        int exitCode = runGeothermalImport(
                berlinWfs(), wfsAnswering(GeothermalPermissionResponses.responderWithSixOfEightAreas()));

        assertThat(exitCode).isEqualTo(1);
        assertThat(activeVersionId(GEOTHERMAL_SOURCE_ID)).isEqualTo(previous);
        assertThat(geothermalAreasOf(previous)).isEqualTo(GeothermalPermissionResponses.EXPECTED_AREAS);
        assertThat(singleLong(
                        "SELECT count(*) FROM data_version WHERE source_id = ? AND status = 'FAILED'",
                        GEOTHERMAL_SOURCE_ID))
                .isEqualTo(1);
    }

    @Test
    void givenNoGeothermalPermissionProperties_whenTheContextStarts_thenTheyHaveTheDefaultsOfThePlan() {
        try (ConfigurableApplicationContext context = startContext()) {
            BerlinGeothermalPermissionWfsProperties properties =
                    context.getBean(BerlinGeothermalPermissionWfsProperties.class);

            assertThat(properties.baseUrl())
                    .isEqualTo(URI.create("https://gdi.berlin.de/services/wfs/geologie_rupelton"));
            assertThat(properties.pageSize()).isEqualTo(5000);
            assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(60));
            assertThat(context.getBean(ImportPlausibilityProperties.class).maxAreaDropPercent())
                    .containsEntry("berlin-geothermal-permission", 20);
        }
    }

    // --- #146 / US-306: the Berlin solar potential is its own source berlin-solar-potential ---

    @Test
    void givenReachableSolarWfs_whenImportRunsWithSourceBerlinSolarPotential_thenAllBuildingsAreInTheActiveVersion(
            CapturedOutput output) throws SQLException {
        WfsStubServer berlin = berlinWfs();

        int exitCode = runSolarImport(berlin, wfsAnswering(SolarPotentialResponses.responder()));

        assertThat(exitCode).isZero();
        long versionId = activeVersionId(BERLIN_SOLAR_SOURCE_ID);
        assertThat(solarAreasOf(versionId)).isEqualTo(SolarPotentialResponses.EXPECTED_AREAS);
        assertThat(singleString(
                        "SELECT count(*)::text FROM building_check_area WHERE data_version_id = ?"
                                + " AND ST_SRID(geom) = 4326 AND GeometryType(geom) = 'MULTIPOLYGON' AND ST_IsValid(geom)"
                                + " AND ST_X(ST_Centroid(geom)) BETWEEN 13.0 AND 13.8"
                                + " AND ST_Y(ST_Centroid(geom)) BETWEEN 52.3 AND 52.7",
                        versionId))
                .as("valid multipolygons in EPSG:4326 inside Berlin")
                .isEqualTo("5");
        assertThat(output)
                .contains("areas {SOLAR_POTENTIAL=5}")
                .contains("missing values {SOLAR_POTENTIAL=1}")
                .contains("anomalies {anzahl_standardmodule=1, ist_denkmal=1, potenzielle_leistung=1,"
                        + " solarrechner_link=1}");
        assertThat(berlin.requests())
                .as("requests to the Berlin heat supply WFS")
                .isEmpty();
        assertThat(totalVersionCount()).as("data versions of all sources").isEqualTo(1);
    }

    @Test
    void givenSourceBerlinSolarPotential_whenImportRuns_thenThePagesAreRequestedInIdOrderWithTheConfiguredPageSize() {
        WfsStubServer solar = wfsAnswering(SolarPotentialResponses.responder());

        int exitCode = runSolarImport(berlinWfs(), solar);

        assertThat(exitCode).isZero();
        assertThat(solar.requests()).extracting(StubRequest::startIndex).containsExactly(0, 2, 4);
        assertThat(solar.requests()).allSatisfy(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo(BerlinSolarPotentialWfsFixtures.TYPE_NAME);
            assertThat(request.parameter("SORTBY")).isEqualTo("id ASC");
            assertThat(request.parameter("COUNT")).isEqualTo(String.valueOf(SOLAR_PAGE_SIZE));
        });
    }

    @Test
    void givenSourceBerlinSolarPotential_whenImportRuns_thenTheVersionHoldsDataSetLicenseCreditAndImportDate()
            throws SQLException {
        LocalDate before = LocalDate.now(BERLIN_ZONE);

        int exitCode = runSolarImport(berlinWfs(), wfsAnswering(SolarPotentialResponses.responder()));

        LocalDate after = LocalDate.now(BERLIN_ZONE);
        assertThat(exitCode).isZero();
        long versionId = activeVersionId(BERLIN_SOLAR_SOURCE_ID);
        assertThat(singleString(
                        "SELECT concat_ws('|', data_set, license_id, license_name, license_url,"
                                + " coalesce(attribution_text, '-'), data_date_kind) FROM data_version WHERE id = ?",
                        versionId))
                .isEqualTo("SOLAR_POTENTIAL|dl-de/zero-2-0|Datenlizenz Deutschland – Zero – Version 2.0"
                        + "|https://www.govdata.de/dl-de/zero-2-0"
                        + "|Geoportal Berlin / Solarpotenzial - Solarrechner (Umweltatlas)|IMPORT_DATE");
        assertThat(dataDateOf(versionId)).isBetween(before, after);
    }

    @Test
    void givenAnActiveSolarVersion_whenTheImportRunsAgain_thenTheNewVersionIsActiveAndTheOldOneSuperseded()
            throws SQLException {
        assertThat(runSolarImport(berlinWfs(), wfsAnswering(SolarPotentialResponses.responder())))
                .isZero();
        long previous = activeVersionId(BERLIN_SOLAR_SOURCE_ID);

        int exitCode = runSolarImport(berlinWfs(), wfsAnswering(SolarPotentialResponses.responder()));

        assertThat(exitCode).isZero();
        assertThat(activeVersionId(BERLIN_SOLAR_SOURCE_ID)).isNotEqualTo(previous);
        assertThat(statusOf(previous)).isEqualTo("SUPERSEDED");
    }

    @Test
    void givenAnActiveSolarVersion_whenALaterPageAnswersHttp500_thenExitCodeIsOneAndThePreviousVersionStaysActive(
            CapturedOutput output) throws SQLException {
        assertFailingSolarRunKeepsTheActiveVersion(SolarPotentialResponses.responderFailingAfterTheFirstPage(), 2);
        assertThat(output).contains("Import failed").contains(BERLIN_SOLAR_SOURCE_ID + " (SOLAR_POTENTIAL)");
    }

    @Test
    void givenAnActiveSolarVersion_whenOnlyThreeOfFiveBuildingsAreRead_thenExitCodeIsOneAndThePreviousVersionStays(
            CapturedOutput output) throws SQLException {
        assertFailingSolarRunKeepsTheActiveVersion(SolarPotentialResponses.responderWithThreeBuildings(), 3);
        assertThat(output).contains("returned 3 areas, fewer than 80 % of the 5 areas of the active version");
    }

    /** The buildings stored before the failure stay in the failed version. */
    private void assertFailingSolarRunKeepsTheActiveVersion(
            Function<StubRequest, StubResponse> failing, int buildingsInFailedVersion) throws SQLException {
        assertThat(runSolarImport(berlinWfs(), wfsAnswering(SolarPotentialResponses.responder())))
                .isZero();
        long previous = activeVersionId(BERLIN_SOLAR_SOURCE_ID);

        int exitCode = runSolarImport(berlinWfs(), wfsAnswering(failing));

        assertThat(exitCode).isEqualTo(1);
        assertThat(activeVersionId(BERLIN_SOLAR_SOURCE_ID)).isEqualTo(previous);
        assertThat(versionCount(BERLIN_SOLAR_SOURCE_ID)).isEqualTo(2);
        assertThat(solarAreasOf(previous)).isEqualTo(SolarPotentialResponses.EXPECTED_AREAS);
        assertThat(solarAreasOf(failedVersionId(BERLIN_SOLAR_SOURCE_ID))).hasSize(buildingsInFailedVersion);
    }

    @Test
    void givenNoSolarProperties_whenTheContextStarts_thenTheyHaveTheDefaultsOfThePlan() {
        try (ConfigurableApplicationContext context = startContext()) {
            BerlinSolarPotentialWfsProperties properties = context.getBean(BerlinSolarPotentialWfsProperties.class);

            assertThat(properties.baseUrl())
                    .isEqualTo(URI.create("https://gdi.berlin.de/services/wfs/ua_solarpotenzial_solarrechner"));
            assertThat(properties.pageSize()).isEqualTo(5000);
            assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(60));
            assertThat(context.getBean(ImportPlausibilityProperties.class).maxAreaDropPercent())
                    .containsEntry("berlin-solar-potential", 20);
        }
    }

    // --- #159 / US-306: the Hamburg solar potential is its own source hamburg-solar-potential ---

    /** Criteria 2 to 7: six buildings in batches of two. */
    @Test
    void givenReachableHamburgSolarWfs_whenImportRunsWithItsSource_thenAllBuildingsAreInTheActiveVersion(
            CapturedOutput output) throws SQLException {
        WfsStubServer hamburg = hamburgWfs();

        int exitCode = runHamburgSolarImport(hamburg, wfsAnswering(HamburgSolarPotentialResponses.responder()));

        assertThat(exitCode).isZero();
        long versionId = activeVersionId(HAMBURG_SOLAR_SOURCE_ID);
        assertThat(solarAreasOf(versionId)).isEqualTo(HamburgSolarPotentialResponses.EXPECTED_AREAS);
        assertThat(roofSidesOf(versionId)).isEqualTo(HamburgSolarPotentialResponses.EXPECTED_ROOF_SIDES);
        assertThat(singleString(
                        "SELECT count(*)::text FROM building_check_area WHERE data_version_id = ?"
                                + " AND ST_SRID(geom) = 4326 AND GeometryType(geom) = 'MULTIPOLYGON' AND ST_IsValid(geom)"
                                + " AND ST_X(ST_Centroid(geom)) BETWEEN 9.7 AND 10.4"
                                + " AND ST_Y(ST_Centroid(geom)) BETWEEN 53.3 AND 53.8",
                        versionId))
                .as("valid multipolygons in EPSG:4326 inside Hamburg")
                .isEqualTo("6");
        assertThat(output)
                .contains("areas {SOLAR_POTENTIAL=6}")
                .contains("missing values {SOLAR_POTENTIAL=1}")
                .contains("anomalies {aspect=1, buildingid=1, calcurl_pv=1, pvarea=1}");
        assertThat(hamburg.requests())
                .as("requests to the Hamburg target scenario WFS")
                .isEmpty();
        assertThat(totalVersionCount()).as("data versions of all sources").isEqualTo(1);
    }

    /** Criterion 8, US-105. */
    @Test
    void givenSourceHamburgSolarPotential_whenImportRuns_thenTheVersionHoldsDataSetLicenseAttributionAndImportDate()
            throws SQLException {
        LocalDate before = LocalDate.now(BERLIN_ZONE);

        int exitCode = runHamburgSolarImport(hamburgWfs(), wfsAnswering(HamburgSolarPotentialResponses.responder()));

        LocalDate after = LocalDate.now(BERLIN_ZONE);
        assertThat(exitCode).isZero();
        long versionId = activeVersionId(HAMBURG_SOLAR_SOURCE_ID);
        assertThat(singleString(
                        "SELECT concat_ws('|', data_set, license_id, license_name, license_url, attribution_text,"
                                + " data_date_kind) FROM data_version WHERE id = ?",
                        versionId))
                .isEqualTo("SOLAR_POTENTIAL|dl-de/by-2-0|Datenlizenz Deutschland – Namensnennung – Version 2.0"
                        + "|https://www.govdata.de/dl-de/by-2-0"
                        + "|Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)"
                        + "|IMPORT_DATE");
        assertThat(dataDateOf(versionId)).isBetween(before, after);
    }

    @Test
    void givenAnActiveHamburgSolarVersion_whenTheImportRunsAgain_thenTheNewVersionIsActiveAndTheOldOneSuperseded()
            throws SQLException {
        assertThat(runHamburgSolarImport(hamburgWfs(), wfsAnswering(HamburgSolarPotentialResponses.responder())))
                .isZero();
        long previous = activeVersionId(HAMBURG_SOLAR_SOURCE_ID);

        int exitCode = runHamburgSolarImport(hamburgWfs(), wfsAnswering(HamburgSolarPotentialResponses.responder()));

        assertThat(exitCode).isZero();
        long current = activeVersionId(HAMBURG_SOLAR_SOURCE_ID);
        assertThat(current).isNotEqualTo(previous);
        assertThat(statusOf(previous)).isEqualTo("SUPERSEDED");
        assertThat(solarAreasOf(current)).isEqualTo(HamburgSolarPotentialResponses.EXPECTED_AREAS);
        assertThat(roofSidesOf(current)).isEqualTo(HamburgSolarPotentialResponses.EXPECTED_ROOF_SIDES);
    }

    /** #192 criterion 6. */
    @Test
    void givenAnActiveHamburgSolarVersion_whenRoofSidesAreIncomplete_thenExitCodeIsOneAndThePreviousVersionStays(
            CapturedOutput output) throws SQLException {
        assertFailingHamburgSolarRunKeepsTheActiveVersion(
                HamburgSolarPotentialResponses.responderWithIncompleteRoofSides(), 0);
        assertThat(output).contains("Import failed").contains(HAMBURG_SOLAR_SOURCE_ID + " (SOLAR_POTENTIAL)");
    }

    @Test
    void givenAnActiveHamburgSolarVersion_whenTheWfsAnswersHttp500_thenExitCodeIsOneAndThePreviousVersionStaysActive(
            CapturedOutput output) throws SQLException {
        assertFailingHamburgSolarRunKeepsTheActiveVersion(HamburgSolarPotentialResponses.failingResponder(), 0);
        assertThat(output).contains("Import failed").contains(HAMBURG_SOLAR_SOURCE_ID + " (SOLAR_POTENTIAL)");
    }

    @Test
    void givenAnActiveHamburgSolarVersion_whenOnlyFourOfSixBuildingsAreRead_thenExitCodeIsOneAndThePreviousStays(
            CapturedOutput output) throws SQLException {
        assertFailingHamburgSolarRunKeepsTheActiveVersion(
                HamburgSolarPotentialResponses.responderWithFourBuildings(), 4);
        assertThat(output).contains("returned 4 areas, fewer than 80 % of the 6 areas of the active version");
    }

    private void assertFailingHamburgSolarRunKeepsTheActiveVersion(
            Function<StubRequest, StubResponse> failing, int buildingsInFailedVersion) throws SQLException {
        assertThat(runHamburgSolarImport(hamburgWfs(), wfsAnswering(HamburgSolarPotentialResponses.responder())))
                .isZero();
        long previous = activeVersionId(HAMBURG_SOLAR_SOURCE_ID);

        int exitCode = runHamburgSolarImport(hamburgWfs(), wfsAnswering(failing));

        assertThat(exitCode).isEqualTo(1);
        assertThat(activeVersionId(HAMBURG_SOLAR_SOURCE_ID)).isEqualTo(previous);
        assertThat(versionCount(HAMBURG_SOLAR_SOURCE_ID)).isEqualTo(2);
        assertThat(solarAreasOf(previous)).isEqualTo(HamburgSolarPotentialResponses.EXPECTED_AREAS);
        assertThat(roofSidesOf(previous)).isEqualTo(HamburgSolarPotentialResponses.EXPECTED_ROOF_SIDES);
        assertThat(solarAreasOf(failedVersionId(HAMBURG_SOLAR_SOURCE_ID))).hasSize(buildingsInFailedVersion);
    }

    /** Both cities have the data set SOLAR_POTENTIAL, but each source has its own version. */
    @Test
    void givenAnActiveBerlinSolarVersion_whenTheHamburgSolarImportRuns_thenBothAreActiveSideBySide()
            throws SQLException {
        assertThat(runSolarImport(berlinWfs(), wfsAnswering(SolarPotentialResponses.responder())))
                .isZero();
        long berlinVersionId = activeVersionId(BERLIN_SOLAR_SOURCE_ID);

        int exitCode = runHamburgSolarImport(hamburgWfs(), wfsAnswering(HamburgSolarPotentialResponses.responder()));

        assertThat(exitCode).isZero();
        assertThat(activeVersionId(BERLIN_SOLAR_SOURCE_ID)).isEqualTo(berlinVersionId);
        assertThat(solarAreasOf(berlinVersionId)).isEqualTo(SolarPotentialResponses.EXPECTED_AREAS);
        assertThat(solarAreasOf(activeVersionId(HAMBURG_SOLAR_SOURCE_ID)))
                .isEqualTo(HamburgSolarPotentialResponses.EXPECTED_AREAS);
    }

    @Test
    void givenNoHamburgSolarProperties_whenTheContextStarts_thenTheyHaveTheDefaultsOfThePlan() {
        try (ConfigurableApplicationContext context = startContext()) {
            HamburgSolarPotentialWfsProperties properties = context.getBean(HamburgSolarPotentialWfsProperties.class);

            assertThat(properties.baseUrl())
                    .isEqualTo(URI.create("https://geodienste.hamburg.de/wfs_solarpotenzialanalyse"));
            assertThat(properties.timeout()).isEqualTo(Duration.ofMinutes(20));
            assertThat(properties.downloadDirectory()).isEqualTo(Path.of(System.getProperty("java.io.tmpdir")));
            assertThat(properties.batchSize()).isEqualTo(5000);
            assertThat(context.getBean(ImportPlausibilityProperties.class).maxAreaDropPercent())
                    .containsEntry("hamburg-solar-potential", 20);
        }
    }

    // --- #144 / US-307: the Berlin ground-source yield is its own source berlin-ground-source-yield ---

    @Test
    void givenReachableYieldLayer_whenImportRunsWithSourceBerlinGroundSourceYield_thenAllAreasAreInTheActiveVersion(
            CapturedOutput output) throws SQLException {
        WfsStubServer berlin = berlinWfs();
        WfsStubServer yields = wfsAnswering(GroundSourceYieldResponses.responder());

        int exitCode = runYieldImport(berlin, yields);

        assertThat(exitCode).isZero();
        long versionId = activeVersionId(YIELD_SOURCE_ID);
        assertThat(yieldAreasOf(versionId)).isEqualTo(GroundSourceYieldResponses.EXPECTED_AREAS);
        assertThat(singleString(
                        "SELECT count(*)::text FROM building_check_area WHERE data_version_id = ?"
                                + " AND ST_SRID(geom) = 4326 AND GeometryType(geom) = 'MULTIPOLYGON' AND ST_IsValid(geom)"
                                + " AND ST_X(ST_Centroid(geom)) BETWEEN 13.0 AND 13.8"
                                + " AND ST_Y(ST_Centroid(geom)) BETWEEN 52.3 AND 52.7",
                        versionId))
                .as("valid multipolygons in EPSG:4326 inside Berlin, all but the collapsed area 375")
                .isEqualTo("7");
        assertThat(singleString(
                        "SELECT concat_ws('|', ST_IsValid(geom), GeometryType(geom), ST_SRID(geom), ST_IsEmpty(geom))"
                                + " FROM building_check_area WHERE data_version_id = ? AND area_key = '375'",
                        versionId))
                .as("area 375, whose only ring encloses nothing")
                .isEqualTo("t|MULTIPOLYGON|4326|t");
        assertThat(output)
                .contains("areas {GROUND_SOURCE_YIELD=8}")
                .contains("missing values {GROUND_SOURCE_YIELD=3}")
                .contains("unknown source values [" + GroundSourceYieldResponses.UNLISTED_VALUE + "]")
                .contains("anomalies {entzug=2, geometry=1}");
        assertThat(berlin.requests())
                .as("requests to the Berlin heat supply WFS")
                .isEmpty();
        assertThat(totalVersionCount()).as("data versions of all sources").isEqualTo(1);
    }

    @Test
    void givenSourceBerlinGroundSourceYield_whenImportRuns_thenTheLayerIsRequestedByIdWithTheConfiguredPageSize() {
        WfsStubServer yields = wfsAnswering(GroundSourceYieldResponses.responder());

        int exitCode = runYieldImport(berlinWfs(), yields);

        assertThat(exitCode).isZero();
        assertThat(yields.requests()).hasSize(4).allSatisfy(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo(BerlinGroundSourceYieldWfsFixtures.TYPE_NAME);
            assertThat(request.parameter("SORTBY")).isEqualTo("id ASC");
            assertThat(request.parameter("COUNT")).isEqualTo(String.valueOf(YIELD_PAGE_SIZE));
        });
    }

    @Test
    void givenSourceBerlinGroundSourceYield_whenImportRuns_thenTheVersionHoldsDataSetLicenseAttributionAndImportDate()
            throws SQLException {
        LocalDate before = LocalDate.now(BERLIN_ZONE);

        int exitCode = runYieldImport(berlinWfs(), wfsAnswering(GroundSourceYieldResponses.responder()));

        LocalDate after = LocalDate.now(BERLIN_ZONE);
        assertThat(exitCode).isZero();
        long versionId = activeVersionId(YIELD_SOURCE_ID);
        assertThat(singleString(
                        "SELECT concat_ws('|', data_set, license_id, license_name, license_url,"
                                + " coalesce(attribution_text, '-'), data_date_kind) FROM data_version WHERE id = ?",
                        versionId))
                .isEqualTo("GROUND_SOURCE_YIELD|dl-de/zero-2-0|Datenlizenz Deutschland – Zero – Version 2.0"
                        + "|https://www.govdata.de/dl-de/zero-2-0|Geoportal Berlin / Geothermisches Potenzial (Umweltatlas)"
                        + "|IMPORT_DATE");
        assertThat(dataDateOf(versionId)).isBetween(before, after);
    }

    @Test
    void givenAnActiveYieldVersion_whenTheImportRunsAgain_thenTheNewVersionIsActiveAndTheOldOneSuperseded()
            throws SQLException {
        assertThat(runYieldImport(berlinWfs(), wfsAnswering(GroundSourceYieldResponses.responder())))
                .isZero();
        long previous = activeVersionId(YIELD_SOURCE_ID);

        int exitCode = runYieldImport(berlinWfs(), wfsAnswering(GroundSourceYieldResponses.responder()));

        assertThat(exitCode).isZero();
        long current = activeVersionId(YIELD_SOURCE_ID);
        assertThat(current).isNotEqualTo(previous);
        assertThat(statusOf(previous)).isEqualTo("SUPERSEDED");
        assertThat(yieldAreasOf(current)).isEqualTo(GroundSourceYieldResponses.EXPECTED_AREAS);
    }

    @Test
    void givenAnActiveYieldVersion_whenTheSecondPageAnswersHttp500_thenExitCodeIsOneAndThePreviousVersionStaysActive(
            CapturedOutput output) throws SQLException {
        assertThat(runYieldImport(berlinWfs(), wfsAnswering(GroundSourceYieldResponses.responder())))
                .isZero();
        long previous = activeVersionId(YIELD_SOURCE_ID);

        int exitCode =
                runYieldImport(berlinWfs(), wfsAnswering(GroundSourceYieldResponses.responderWithFailingSecondPage()));

        assertThat(exitCode).isEqualTo(1);
        assertThat(output).contains("Import failed").contains(YIELD_SOURCE_ID);
        assertThat(activeVersionId(YIELD_SOURCE_ID)).isEqualTo(previous);
        assertThat(versionCount(YIELD_SOURCE_ID))
                .as("data versions after the failed run (the active one and the failed one without areas)")
                .isEqualTo(2);
        assertThat(yieldAreasOf(failedVersionId(YIELD_SOURCE_ID))).isEmpty();
        assertThat(yieldAreasOf(previous)).isEqualTo(GroundSourceYieldResponses.EXPECTED_AREAS);
    }

    /** Six of eight areas are a drop of 25 %, more than the default limit of 20 %. */
    @Test
    void givenAnActiveYieldVersion_whenTheWfsReturnsAnImplausibleDrop_thenExitCodeIsOneAndTheOldVersionStaysActive()
            throws SQLException {
        assertThat(runYieldImport(berlinWfs(), wfsAnswering(GroundSourceYieldResponses.responder())))
                .isZero();
        long previous = activeVersionId(YIELD_SOURCE_ID);

        int exitCode =
                runYieldImport(berlinWfs(), wfsAnswering(GroundSourceYieldResponses.responderWithSixOfEightAreas()));

        assertThat(exitCode).isEqualTo(1);
        assertThat(activeVersionId(YIELD_SOURCE_ID)).isEqualTo(previous);
        assertThat(yieldAreasOf(previous)).isEqualTo(GroundSourceYieldResponses.EXPECTED_AREAS);
        assertThat(singleLong(
                        "SELECT count(*) FROM data_version WHERE source_id = ? AND status = 'FAILED'", YIELD_SOURCE_ID))
                .isEqualTo(1);
    }

    @Test
    void givenNoGroundSourceYieldProperties_whenTheContextStarts_thenTheyHaveTheDefaultsOfThePlan() {
        try (ConfigurableApplicationContext context = startContext()) {
            BerlinGroundSourceYieldWfsProperties properties =
                    context.getBean(BerlinGroundSourceYieldWfsProperties.class);

            assertThat(properties.baseUrl())
                    .isEqualTo(URI.create("https://gdi.berlin.de/services/wfs/ua_geothermisches_potenzial"));
            assertThat(properties.pageSize()).isEqualTo(5000);
            assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(60));
            assertThat(context.getBean(ImportPlausibilityProperties.class).maxAreaDropPercent())
                    .containsEntry("berlin-ground-source-yield", 20);
        }
    }

    // --- #110 / US-304: the Hamburg heating mix is its own source hamburg-heating-mix ---

    @Test
    void givenReachableHeatingMixLayer_whenImportRunsWithSourceHamburgHeatingMix_thenAllAreasAreInTheActiveVersion(
            CapturedOutput output) throws SQLException {
        WfsStubServer hamburg = hamburgWfs();

        int exitCode = runHeatingMixImport(hamburg, wfsAnswering(HeatingMixResponses.responder()));

        assertThat(exitCode).isZero();
        long versionId = activeVersionId(HEATING_MIX_SOURCE_ID);
        assertThat(heatingMixAreasOf(versionId)).isEqualTo(HeatingMixResponses.EXPECTED_AREAS);
        assertThat(singleString(
                        "SELECT count(*)::text FROM building_check_area WHERE data_version_id = ?"
                                + " AND ST_SRID(geom) = 4326 AND GeometryType(geom) = 'MULTIPOLYGON' AND ST_IsValid(geom)"
                                + " AND ST_X(ST_Centroid(geom)) BETWEEN 9.7 AND 10.4"
                                + " AND ST_Y(ST_Centroid(geom)) BETWEEN 53.3 AND 53.8",
                        versionId))
                .as("valid multipolygons in EPSG:4326 inside Hamburg")
                .isEqualTo("5");
        assertThat(output)
                .contains("areas {HEATING_MIX=5}")
                .contains("missing values {HEATING_MIX=2}")
                .contains("anomalies {sum of building shares=1}");
        assertThat(hamburg.requests())
                .as("requests to the Hamburg target scenario WFS")
                .isEmpty();
        assertThat(totalVersionCount()).as("data versions of all sources").isEqualTo(1);
    }

    @Test
    void givenSourceHamburgHeatingMix_whenImportRuns_thenOnlyTheSevenNeededPropertiesOfTheLayerAreRequested() {
        WfsStubServer heatingMix = wfsAnswering(HeatingMixResponses.responder());

        int exitCode = runHeatingMixImport(hamburgWfs(), heatingMix);

        assertThat(exitCode).isZero();
        assertThat(heatingMix.requests()).hasSize(2).allSatisfy(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo(HamburgHeatingMixWfsFixtures.TYPE_NAME);
            assertThat(request.parameter("PROPERTYNAME").split(","))
                    .hasSize(7)
                    .contains("de.hh.up:gebietseinheit", "de.hh.up:geom")
                    .allMatch(name -> !name.contains("waermenetzbetreiber"));
        });
    }

    @Test
    void givenSourceHamburgHeatingMix_whenImportRuns_thenTheVersionHoldsDataSetLicenseCreditAndImportDate()
            throws SQLException {
        LocalDate before = LocalDate.now(BERLIN_ZONE);

        int exitCode = runHeatingMixImport(hamburgWfs(), wfsAnswering(HeatingMixResponses.responder()));

        LocalDate after = LocalDate.now(BERLIN_ZONE);
        assertThat(exitCode).isZero();
        long versionId = activeVersionId(HEATING_MIX_SOURCE_ID);
        assertThat(singleString(
                        "SELECT concat_ws('|', data_set, license_id, license_name, license_url,"
                                + " coalesce(attribution_text, '-'), data_date_kind) FROM data_version WHERE id = ?",
                        versionId))
                .isEqualTo("HEATING_MIX|dl-de/zero-2-0|Datenlizenz Deutschland – Zero – Version 2.0"
                        + "|https://www.govdata.de/dl-de/zero-2-0"
                        + "|Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft"
                        + " / Aktuelle Wärmeversorgung - kommunale Wärmeplanung Hamburg"
                        + "|IMPORT_DATE");
        assertThat(dataDateOf(versionId)).isBetween(before, after);
    }

    @Test
    void givenAnActiveHeatingMixVersion_whenTheImportRunsAgain_thenTheNewVersionIsActiveAndTheOldOneSuperseded()
            throws SQLException {
        assertThat(runHeatingMixImport(hamburgWfs(), wfsAnswering(HeatingMixResponses.responder())))
                .isZero();
        long previous = activeVersionId(HEATING_MIX_SOURCE_ID);

        int exitCode = runHeatingMixImport(hamburgWfs(), wfsAnswering(HeatingMixResponses.responder()));

        assertThat(exitCode).isZero();
        long current = activeVersionId(HEATING_MIX_SOURCE_ID);
        assertThat(current).isNotEqualTo(previous);
        assertThat(statusOf(previous)).isEqualTo("SUPERSEDED");
        assertThat(heatingMixAreasOf(current)).isEqualTo(HeatingMixResponses.EXPECTED_AREAS);
    }

    @Test
    void givenAnActiveHeatingMixVersion_whenTheFeaturesAnswerHttp500_thenExitCodeIsOneAndThePreviousVersionStaysActive(
            CapturedOutput output) throws SQLException {
        assertThat(runHeatingMixImport(hamburgWfs(), wfsAnswering(HeatingMixResponses.responder())))
                .isZero();
        long previous = activeVersionId(HEATING_MIX_SOURCE_ID);

        int exitCode =
                runHeatingMixImport(hamburgWfs(), wfsAnswering(HeatingMixResponses.responderWithFailingFeatures()));

        assertThat(exitCode).isEqualTo(1);
        assertThat(output).contains("Import failed").contains(HEATING_MIX_SOURCE_ID);
        assertThat(activeVersionId(HEATING_MIX_SOURCE_ID)).isEqualTo(previous);
        assertThat(versionCount(HEATING_MIX_SOURCE_ID))
                .as("data versions after the failed run (the active one and the failed one without areas)")
                .isEqualTo(2);
        assertThat(heatingMixAreasOf(failedVersionId(HEATING_MIX_SOURCE_ID))).isEmpty();
        assertThat(heatingMixAreasOf(previous)).isEqualTo(HeatingMixResponses.EXPECTED_AREAS);
    }

    /** Three of five areas are a drop of 40 %, more than the default limit of 20 %. */
    @Test
    void givenAnActiveHeatingMixVersion_whenTheWfsReturnsAnImplausibleDrop_thenExitCodeIsOneAndTheOldVersionStays()
            throws SQLException {
        assertThat(runHeatingMixImport(hamburgWfs(), wfsAnswering(HeatingMixResponses.responder())))
                .isZero();
        long previous = activeVersionId(HEATING_MIX_SOURCE_ID);

        int exitCode =
                runHeatingMixImport(hamburgWfs(), wfsAnswering(HeatingMixResponses.responderWithThreeOfFiveAreas()));

        assertThat(exitCode).isEqualTo(1);
        assertThat(activeVersionId(HEATING_MIX_SOURCE_ID)).isEqualTo(previous);
        assertThat(heatingMixAreasOf(previous)).isEqualTo(HeatingMixResponses.EXPECTED_AREAS);
        assertThat(singleLong(
                        "SELECT count(*) FROM data_version WHERE source_id = ? AND status = 'FAILED'",
                        HEATING_MIX_SOURCE_ID))
                .isEqualTo(1);
    }

    @Test
    void givenNoHeatingMixProperties_whenTheContextStarts_thenTheyHaveTheDefaultsOfThePlan() {
        try (ConfigurableApplicationContext context = startContext()) {
            HamburgHeatingMixWfsProperties properties = context.getBean(HamburgHeatingMixWfsProperties.class);

            assertThat(properties.baseUrl())
                    .isEqualTo(URI.create("https://geodienste.hamburg.de/wfs_aktuelle_waermeversorgung_kwp"));
            assertThat(properties.timeout()).isEqualTo(Duration.ofMinutes(5));
            assertThat(properties.downloadDirectory()).isEqualTo(Path.of(System.getProperty("java.io.tmpdir")));
            assertThat(context.getBean(HamburgHeatingMixProperties.class).shareSumTolerance())
                    .isEqualTo(0.0);
            assertThat(context.getBean(ImportPlausibilityProperties.class).maxAreaDropPercent())
                    .containsEntry("hamburg-heating-mix", 20);
        }
    }

    /** BG00003 has the sum 99: no information by default, stored with a tolerance of one percentage point. */
    @Test
    void givenAConfiguredShareSumTolerance_whenTheHeatingMixImportRuns_thenSharesWithinItAreStored(
            CapturedOutput output) throws SQLException {
        int exitCode = runHeatingMixImport(
                hamburgWfs(),
                wfsAnswering(HeatingMixResponses.responder()),
                "--myheatplan.import.hamburg-heating-mix.share-sum-tolerance=1.0");

        assertThat(exitCode).isZero();
        assertThat(heatingMixAreasOf(activeVersionId(HEATING_MIX_SOURCE_ID)))
                .hasSize(HeatingMixResponses.EXPECTED_AREAS.size())
                .contains("HAMBURG|BG00003|HEATING_MIX|0|21|0|77|1");
        assertThat(output).contains("missing values {HEATING_MIX=1}").doesNotContain("sum of building shares");
    }

    // --- context: wiring of both sources (#51) ---

    @Test
    void givenNoHamburgProperties_whenTheContextStarts_thenTheHamburgWfsPropertiesHaveTheDefaultsOfTheSettings() {
        HamburgWfsSettings defaults = HamburgWfsSettings.defaults();

        try (ConfigurableApplicationContext context = startContext()) {
            HamburgWfsProperties properties = context.getBean(HamburgWfsProperties.class);

            assertThat(properties.baseUrl()).isEqualTo(defaults.baseUrl());
            assertThat(properties.timeout()).isEqualTo(defaults.timeout());
            assertThat(properties.downloadDirectory()).isEqualTo(defaults.downloadDirectory());
        }
    }

    @Test
    void givenTheImportContext_whenItStarts_thenAllSourcesCanBeSelectedAndNothingIsImportedYet() throws SQLException {
        try (ConfigurableApplicationContext context = startContext()) {
            ImportSourceSelection selection = context.getBean(ImportSourceSelection.class);

            assertThat(selection.sourceNames())
                    .containsExactly(
                            "berlin",
                            "berlin-addresses",
                            "berlin-buildings",
                            "berlin-geothermal-permission",
                            "berlin-ground-source-yield",
                            "berlin-solar-potential",
                            "hamburg",
                            "hamburg-addresses",
                            "hamburg-heat-pump-potential",
                            "hamburg-heating-mix",
                            "hamburg-solar-potential");
            assertThat(selection.sourceNames())
                    .as("wired sources match the names checked before the context starts")
                    .containsExactlyElementsOf(ImportSourceNames.ALL);
        }
        assertThat(totalVersionCount())
                .as("data versions after starting the context")
                .isZero();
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

    /** Runs the import process against the stubs with the given extra arguments, e.g. the source. */
    private int runImport(WfsStubServer berlin, WfsStubServer hamburg, String... sourceArguments) {
        return runImport(datasourceArguments(), berlin, hamburg, sourceArguments);
    }

    /** Runs the import process against the given datasource and the stubs with the given extra arguments. */
    private int runImport(
            String[] datasourceArguments, WfsStubServer berlin, WfsStubServer hamburg, String... sourceArguments) {
        String[] wfsArguments = {
            "--myheatplan.import.berlin.wfs.base-url=" + berlin.baseUrl(),
            "--myheatplan.import.hamburg.wfs.base-url=" + hamburg.baseUrl(),
            "--myheatplan.import.hamburg.wfs.download-directory=" + hamburgDownloadDirectory
        };
        return ImportApplication.run(Stream.of(datasourceArguments, wfsArguments, sourceArguments)
                .flatMap(Arrays::stream)
                .toArray(String[]::new));
    }

    /** Starts the import context with the default WFS properties; starting it must not run an import. */
    private static ConfigurableApplicationContext startContext(String... extraArguments) {
        return new SpringApplicationBuilder(ImportApplication.class)
                .web(WebApplicationType.NONE)
                .run(Stream.of(datasourceArguments(), extraArguments)
                        .flatMap(Arrays::stream)
                        .toArray(String[]::new));
    }

    /** Starts the import context with the given extra arguments and closes it again if it started. */
    private static void startAndCloseContext(String... extraArguments) {
        startContext(extraArguments).close();
    }

    /**
     * A datasource on a port nothing listens on; the short connection timeout keeps the failing lock
     * acquisition fast.
     */
    private static String[] unreachableDatasourceArguments() {
        return new String[] {
            "--spring.datasource.url=jdbc:postgresql://localhost:1/none",
            "--spring.datasource.username=none",
            "--spring.datasource.password=none",
            "--spring.datasource.hikari.connection-timeout=1000"
        };
    }

    private static String[] datasourceArguments() {
        return new String[] {
            "--spring.datasource.url=" + POSTGIS.getJdbcUrl(),
            "--spring.datasource.username=" + POSTGIS.getUsername(),
            "--spring.datasource.password=" + POSTGIS.getPassword()
        };
    }

    /** Serves the recorded hits response and the eight recorded Hamburg area units. */
    private WfsStubServer hamburgWfs() {
        String hitsBody = hits(String.valueOf(HAMBURG_AREAS));
        String featureBody = HamburgWfsFixtures.load(TARGET_ONE_AREA_PER_VALUE);
        return wfsAnswering(request -> "hits".equals(request.parameter("RESULTTYPE"))
                ? StubResponse.ok(hitsBody)
                : StubResponse.ok(featureBody));
    }

    /** Serves the recorded three-areas response of each layer as its only page. */
    private WfsStubServer berlinWfs() {
        return berlinWfsServing(BERLIN_LAYERS);
    }

    /** Serves each Berlin layer with only two of its three recorded areas as its only page (#59). */
    private WfsStubServer berlinWfsWithTwoAreas() {
        return berlinWfsServing(BERLIN_LAYERS_TWO_AREAS);
    }

    /** Serves the given response per Berlin layer (type name) as its only page. */
    private WfsStubServer berlinWfsServing(Map<String, String> layers) {
        return wfsAnswering(request -> {
            String body = layers.get(request.parameter("TYPENAMES"));
            return request.startIndex() == 0 ? StubResponse.ok(body) : StubResponse.ok(emptyPageLike(body));
        });
    }

    private static Map<String, String> twoOfThreeAreas(Map<String, String> layers) {
        List<String> keys = List.of(KEY_EXISTING_NETWORK, KEY_PLANNED_EXTENSION);
        return layers.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, layer -> pageWithKeys(layer.getValue(), keys)));
    }

    private static Map<String, String> withChangedCategory2030(Map<String, String> layers) {
        return layers.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        layer -> BERLIN_LAYER_2030.equals(layer.getKey())
                                ? replaceOnce(layer.getValue(), BERLIN_VALUE_2030_BEFORE, BERLIN_VALUE_2030_AFTER)
                                : layer.getValue()));
    }

    /** Runs the address import against the given address stub with two addresses per page. */
    private int runAddressImport(WfsStubServer berlin, WfsStubServer addresses) {
        return runImport(
                berlin,
                hamburgWfs(),
                "--myheatplan.import.berlin-addresses.wfs.base-url=" + addresses.baseUrl(),
                "--myheatplan.import.berlin-addresses.wfs.page-size=" + ADDRESS_PAGE_SIZE,
                SOURCE_BERLIN_ADDRESSES);
    }

    /** Runs the Hamburg address import against the given stub with two addresses per batch. */
    private int runHamburgAddressImport(WfsStubServer hamburg, WfsStubServer addresses) {
        List<String> arguments = new ArrayList<>(hamburgAddressArguments(addresses));
        arguments.add(SOURCE_HAMBURG_ADDRESSES);
        return runImport(berlinWfs(), hamburg, arguments.toArray(String[]::new));
    }

    /** Runs the heat pump potential import against the given stub. */
    private int runHeatPumpImport(WfsStubServer hamburg, WfsStubServer heatPumps) {
        return runImport(
                berlinWfs(),
                hamburg,
                "--myheatplan.import.hamburg-heat-pump-potential.wfs.base-url=" + heatPumps.baseUrl(),
                "--myheatplan.import.hamburg-heat-pump-potential.wfs.download-directory=" + hamburgDownloadDirectory,
                SOURCE_HAMBURG_HEAT_PUMP_POTENTIAL);
    }

    /** Runs the import of the Berlin building layers against the given stub with two blocks per page. */
    private int runBuildingImport(WfsStubServer berlin, WfsStubServer buildings) {
        return runImport(
                berlin,
                hamburgWfs(),
                "--myheatplan.import.berlin-buildings.wfs.base-url=" + buildings.baseUrl(),
                "--myheatplan.import.berlin-buildings.wfs.page-size=" + BUILDINGS_PAGE_SIZE,
                SOURCE_BERLIN_BUILDINGS);
    }

    /** Runs the import of the Berlin geothermal permission against the given stub with two areas per page. */
    private int runGeothermalImport(WfsStubServer berlin, WfsStubServer geothermal) {
        return runImport(
                berlin,
                hamburgWfs(),
                "--myheatplan.import.berlin-geothermal-permission.wfs.base-url=" + geothermal.baseUrl(),
                "--myheatplan.import.berlin-geothermal-permission.wfs.page-size=" + GEOTHERMAL_PAGE_SIZE,
                SOURCE_BERLIN_GEOTHERMAL_PERMISSION);
    }

    /** Runs the import of the Berlin solar potential against the given stub with two buildings per page. */
    private int runSolarImport(WfsStubServer berlin, WfsStubServer solar) {
        return runImport(
                berlin,
                hamburgWfs(),
                "--myheatplan.import.berlin-solar-potential.wfs.base-url=" + solar.baseUrl(),
                "--myheatplan.import.berlin-solar-potential.wfs.page-size=" + SOLAR_PAGE_SIZE,
                SOURCE_BERLIN_SOLAR_POTENTIAL);
    }

    /** Runs the import of the Hamburg solar potential against the given stub with two buildings per batch. */
    private int runHamburgSolarImport(WfsStubServer hamburg, WfsStubServer solar) {
        return runImport(
                berlinWfs(),
                hamburg,
                "--myheatplan.import.hamburg-solar-potential.wfs.base-url=" + solar.baseUrl(),
                "--myheatplan.import.hamburg-solar-potential.wfs.download-directory=" + hamburgDownloadDirectory,
                "--myheatplan.import.hamburg-solar-potential.wfs.batch-size=" + HAMBURG_SOLAR_BATCH_SIZE,
                SOURCE_HAMBURG_SOLAR_POTENTIAL);
    }

    /** Runs the import of the Berlin ground-source yield against the given stub with two areas per page. */
    private int runYieldImport(WfsStubServer berlin, WfsStubServer yields) {
        return runImport(
                berlin,
                hamburgWfs(),
                "--myheatplan.import.berlin-ground-source-yield.wfs.base-url=" + yields.baseUrl(),
                "--myheatplan.import.berlin-ground-source-yield.wfs.page-size=" + YIELD_PAGE_SIZE,
                SOURCE_BERLIN_GROUND_SOURCE_YIELD);
    }

    /** Runs the import of the Hamburg heating mix against the given stub. */
    private int runHeatingMixImport(WfsStubServer hamburg, WfsStubServer heatingMix, String... furtherArguments) {
        List<String> arguments = new ArrayList<>(List.of(
                "--myheatplan.import.hamburg-heating-mix.wfs.base-url=" + heatingMix.baseUrl(),
                "--myheatplan.import.hamburg-heating-mix.wfs.download-directory=" + hamburgDownloadDirectory,
                SOURCE_HAMBURG_HEATING_MIX));
        arguments.addAll(List.of(furtherArguments));
        return runImport(berlinWfs(), hamburg, arguments.toArray(String[]::new));
    }

    /** Points the Hamburg address source at the given stub; the source argument is not part of it. */
    private List<String> hamburgAddressArguments(WfsStubServer addresses) {
        return List.of(
                "--myheatplan.import.hamburg-addresses.wfs.base-url=" + addresses.baseUrl(),
                "--myheatplan.import.hamburg-addresses.wfs.download-directory=" + hamburgDownloadDirectory,
                "--myheatplan.import.hamburg-addresses.wfs.batch-size=" + HAMBURG_ADDRESS_BATCH_SIZE);
    }

    /** Serves the recorded boroughs and the given address members with matching hits. */
    private WfsStubServer hamburgAddressWfs(List<String> addressMembers) {
        return wfsAnswering(HamburgAddressWfsFixtures.responder(addressMembers));
    }

    /**
     * Rathausmarkt 1, Rathausmarkt 1 a bahnhof, Abbestraße 44 hth, Gazellenkamp 74 a and Allermöher Deich 33 as
     * recorded: four Bezirke, single-letter and multi-word suffixes.
     */
    private static List<String> fiveHamburgAddressMembers() {
        return HamburgAddressWfsFixtures.members(
                HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_1,
                HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_1_A_BAHNHOF,
                HamburgAddressWfsFixtures.KEY_ABBESTRASSE_44_HTH,
                HamburgAddressWfsFixtures.KEY_GAZELLENKAMP_74_A,
                HamburgAddressWfsFixtures.KEY_ALLERMOEHER_DEICH_33);
    }

    /** Werderstraße 20, Werderstraße 20 A and Rathausstraße 15 as recorded, in adr_ident order. */
    private static List<String> threeAddressMembers() {
        return BerlinAddressWfsFixtures.allMembers();
    }

    /** The members as pages of {@link #ADDRESS_PAGE_SIZE} by STARTINDEX, numberMatched = member count. */
    private static Map<Integer, String> addressPages(List<String> members) {
        String numberMatched = String.valueOf(members.size());
        Map<Integer, String> pages = new HashMap<>();
        for (int start = 0; start < members.size(); start += ADDRESS_PAGE_SIZE) {
            pages.put(
                    start,
                    BerlinAddressWfsFixtures.page(
                            numberMatched,
                            members.subList(start, Math.min(start + ADDRESS_PAGE_SIZE, members.size()))));
        }
        return pages;
    }

    /** Serves the page of the requested STARTINDEX of the address layer; HTTP 404 for anything else. */
    private WfsStubServer addressWfs(Map<Integer, String> pagesByStartIndex) {
        return wfsAnswering(request -> {
            String body = BerlinAddressWfsFixtures.TYPE_NAME.equals(request.parameter("TYPENAMES"))
                    ? pagesByStartIndex.get(request.startIndex())
                    : null;
            return body == null ? StubResponse.status(404, "unexpected request") : StubResponse.ok(body);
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

    /** Installs a trigger that rejects every deletion of a data version; {@link #cleanTables()} drops it. */
    private static void blockDeletingDataVersions() throws SQLException {
        execute("CREATE OR REPLACE FUNCTION " + BLOCK_DELETE_TRIGGER + "() RETURNS trigger LANGUAGE plpgsql AS"
                + " $$ BEGIN RAISE EXCEPTION '" + BLOCK_DELETE_MESSAGE + "'; END $$");
        execute("CREATE TRIGGER " + BLOCK_DELETE_TRIGGER + " BEFORE DELETE ON data_version FOR EACH ROW"
                + " EXECUTE FUNCTION " + BLOCK_DELETE_TRIGGER + "()");
    }

    /** Id and status of every version of the source as {@code id:status}, ordered by id. */
    private static List<String> versionsOf(String sourceId) throws SQLException {
        try (Connection connection = connect();
                PreparedStatement statement = connection.prepareStatement(
                        "SELECT id, status FROM data_version WHERE source_id = ? ORDER BY id")) {
            statement.setString(1, sourceId);
            try (ResultSet result = statement.executeQuery()) {
                List<String> versions = new ArrayList<>();
                while (result.next()) {
                    versions.add(result.getLong(1) + ":" + result.getString(2));
                }
                return versions;
            }
        }
    }

    private static String statusOf(long versionId) throws SQLException {
        return singleString("SELECT status FROM data_version WHERE id = ?", versionId);
    }

    private static LocalDate dataDateOf(long versionId) throws SQLException {
        return LocalDate.parse(singleString("SELECT data_date::text FROM data_version WHERE id = ?", versionId));
    }

    private static String dataDateKindOf(long versionId) throws SQLException {
        return singleString("SELECT data_date_kind FROM data_version WHERE id = ?", versionId);
    }

    private static String category2030OfPlannedExtension(long versionId) throws SQLException {
        return singleString(
                "SELECT s.category FROM supply_statement s JOIN heat_supply_area a ON a.id = s.area_id"
                        + " WHERE a.data_version_id = ? AND a.area_key = '" + KEY_PLANNED_EXTENSION + "'"
                        + " AND s.reference_year = 2030",
                versionId);
    }

    private static List<String> withoutStatement2030OfPlannedExtension(List<String> statements) {
        String changed = KEY_PLANNED_EXTENSION + "|2030|";
        return statements.stream()
                .filter(statement -> !statement.startsWith(changed))
                .toList();
    }

    /** Every heat pump area of the version as {@code city|key|kind|share}, sorted; a missing share is {@code -}. */
    private static List<String> heatPumpAreasOf(long versionId) throws SQLException {
        return stringRows(
                "SELECT concat_ws('|', a.city, a.area_key, a.kind, coalesce(p.building_share_percent::text, '-'))"
                        + " FROM building_check_area a JOIN heat_pump_potential p ON p.area_id = a.id"
                        + " WHERE a.data_version_id = ? ORDER BY a.area_key, a.kind",
                versionId);
    }

    /** Every building area of the version as {@code city|key|kind|value}, sorted; a missing value is {@code -}. */
    private static List<String> buildingAreasOf(long versionId) throws SQLException {
        return stringRows(
                "SELECT concat_ws('|', a.city, a.area_key, a.kind, coalesce(t.category, b.age_class, '-'))"
                        + " FROM building_check_area a LEFT JOIN building_type t ON t.area_id = a.id"
                        + " LEFT JOIN building_age b ON b.area_id = a.id"
                        + " WHERE a.data_version_id = ? AND (t.area_id IS NOT NULL OR b.area_id IS NOT NULL)"
                        + " ORDER BY a.area_key, a.kind",
                versionId);
    }

    /** Every permission area of the version as {@code city|key|kind|value}, sorted; a missing value is {@code -}. */
    private static List<String> geothermalAreasOf(long versionId) throws SQLException {
        return stringRows(
                "SELECT concat_ws('|', a.city, a.area_key, a.kind, coalesce(p.permission_type, '-'))"
                        + " FROM building_check_area a JOIN geothermal_permission p ON p.area_id = a.id"
                        + " WHERE a.data_version_id = ? ORDER BY a.area_key::int",
                versionId);
    }

    /**
     * Every solar area of the version as {@code city|key|kind|area|power|monument|link}, sorted, followed by {@code
     * |note} if there is one; any other missing value is {@code -}.
     */
    private static List<String> solarAreasOf(long versionId) throws SQLException {
        return stringRows(
                "SELECT concat_ws('|', a.city, a.area_key, a.kind, coalesce(s.suitable_area_m2::text, '-'),"
                        + " coalesce(s.peak_power_kw::text, '-'),"
                        + " coalesce(s.monument::text, '-'), coalesce(s.calculator_url, '-'), s.note)"
                        + " FROM building_check_area a JOIN solar_potential s ON s.area_id = a.id"
                        + " WHERE a.data_version_id = ? ORDER BY a.area_key",
                versionId);
    }

    /**
     * Every roof side of the version as {@code key|position|power|yield|slope|direction}, sorted; a missing direction
     * is {@code -}.
     */
    private static List<String> roofSidesOf(long versionId) throws SQLException {
        return stringRows(
                "SELECT concat_ws('|', a.area_key, r.position, r.peak_power_kw, r.yield_kwh_per_kw, r.slope_degrees,"
                        + " coalesce(r.direction_degrees::text, '-'))"
                        + " FROM building_check_area a JOIN solar_roof_side r ON r.area_id = a.id"
                        + " WHERE a.data_version_id = ? ORDER BY a.area_key COLLATE \"C\", r.position",
                versionId);
    }

    /** Every yield area as {@code city|key|kind|class|depth|hours}, sorted; a missing class is {@code -}. */
    private static List<String> yieldAreasOf(long versionId) throws SQLException {
        return stringRows(
                "SELECT concat_ws('|', a.city, a.area_key, a.kind, coalesce(y.yield_class, '-'),"
                        + " y.borehole_depth_metres, y.operating_hours_per_year)"
                        + " FROM building_check_area a JOIN ground_source_yield y ON y.area_id = a.id"
                        + " WHERE a.data_version_id = ? ORDER BY a.area_key::int",
                versionId);
    }

    /**
     * Every heating mix area as {@code city|key|kind|heat network|electric|biogenic|fossil|unknown}, sorted; a missing
     * share is {@code -}.
     */
    private static List<String> heatingMixAreasOf(long versionId) throws SQLException {
        return stringRows(
                "SELECT concat_ws('|', a.city, a.area_key, a.kind, coalesce(m.heat_network_percent::text, '-'),"
                        + " coalesce(m.electric_percent::text, '-'), coalesce(m.biogenic_percent::text, '-'),"
                        + " coalesce(m.fossil_percent::text, '-'), coalesce(m.unknown_percent::text, '-'))"
                        + " FROM building_check_area a JOIN heating_mix m ON m.area_id = a.id"
                        + " WHERE a.data_version_id = ? ORDER BY a.area_key",
                versionId);
    }

    /** City and key of every area of the version as {@code city|key}, sorted. */
    private static List<String> areaKeysOf(long versionId) throws SQLException {
        return stringRows(
                "SELECT city || '|' || area_key FROM heat_supply_area WHERE data_version_id = ? ORDER BY 1", versionId);
    }

    /**
     * Every statement of the version without database ids as {@code key|year|kind|category|qualifier|from|until|
     * networkKind}, sorted.
     */
    private static List<String> statementsOf(long versionId) throws SQLException {
        return stringRows(
                "SELECT concat_ws('|', a.area_key, s.reference_year, s.kind, s.category,"
                        + " coalesce(s.qualifier, '-'), coalesce(s.expected_from::text, '-'),"
                        + " coalesce(s.expected_until::text, '-'), coalesce(s.network_kind, '-'))"
                        + " FROM supply_statement s JOIN heat_supply_area a ON a.id = s.area_id"
                        + " WHERE a.data_version_id = ? ORDER BY 1",
                versionId);
    }

    /** Number of areas of the first version that have an area with the same key and an equal geometry in the other. */
    private static long equalGeometryCount(long versionId, long otherVersionId) throws SQLException {
        return Long.parseLong(singleString(
                "SELECT count(*)::text FROM heat_supply_area x JOIN heat_supply_area y ON y.area_key = x.area_key"
                        + " WHERE x.data_version_id = ? AND y.data_version_id = ? AND ST_Equals(x.geom, y.geom)",
                versionId,
                otherVersionId));
    }

    /** Runs a query with the given id parameters and returns the first column of all rows. */
    private static List<String> stringRows(String sql, long... ids) throws SQLException {
        try (Connection connection = connect();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < ids.length; i++) {
                statement.setLong(i + 1, ids[i]);
            }
            try (ResultSet result = statement.executeQuery()) {
                List<String> rows = new ArrayList<>();
                while (result.next()) {
                    rows.add(result.getString(1));
                }
                return rows;
            }
        }
    }

    /** Runs a query with the given id parameters and returns its single text result. */
    private static String singleString(String sql, long... ids) throws SQLException {
        List<String> rows = stringRows(sql, ids);
        assertThat(rows).as("rows of: " + sql).hasSize(1);
        return rows.getFirst();
    }

    private static long activeVersionId(String sourceId) throws SQLException {
        return singleLong("SELECT id FROM data_version WHERE source_id = ? AND status = 'ACTIVE'", sourceId);
    }

    /** For a source with several data sets, e.g. DS-BER-01. */
    private static long activeVersionId(String sourceId, String dataSet) throws SQLException {
        return singleLong(
                "SELECT id FROM data_version WHERE source_id = ? AND data_set = ? AND status = 'ACTIVE'",
                sourceId,
                dataSet);
    }

    private static long failedVersionId(String sourceId) throws SQLException {
        return singleLong("SELECT id FROM data_version WHERE source_id = ? AND status = 'FAILED'", sourceId);
    }

    private static long activeVersionCount(String sourceId) throws SQLException {
        return singleLong("SELECT count(*) FROM data_version WHERE source_id = ? AND status = 'ACTIVE'", sourceId);
    }

    private static long versionCount(String sourceId) throws SQLException {
        return singleLong("SELECT count(*) FROM data_version WHERE source_id = ?", sourceId);
    }

    private static long totalVersionCount() throws SQLException {
        return singleLong("SELECT count(*) FROM data_version");
    }

    private static long activeAreaCount(String sourceId) throws SQLException {
        return singleLong(
                "SELECT count(*) FROM heat_supply_area a JOIN data_version v ON v.id = a.data_version_id"
                        + " WHERE v.source_id = ? AND v.status = 'ACTIVE'",
                sourceId);
    }

    private static long activeStatementCount(String sourceId) throws SQLException {
        return singleLong(
                "SELECT count(*) FROM supply_statement s JOIN heat_supply_area a ON a.id = s.area_id"
                        + " JOIN data_version v ON v.id = a.data_version_id"
                        + " WHERE v.source_id = ? AND v.status = 'ACTIVE'",
                sourceId);
    }

    /** Runs a query with the given text parameters and returns the single long result. */
    private static long singleLong(String sql, String... parameters) throws SQLException {
        try (Connection connection = connect();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int i = 0; i < parameters.length; i++) {
                statement.setString(i + 1, parameters[i]);
            }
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
