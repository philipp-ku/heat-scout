package de.myheatplan.app.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.adapters.search.web.HeatSupplyTileController;
import de.myheatplan.adapters.search.web.NearestAddressController;
import de.myheatplan.adapters.search.web.PublicBaseUrl;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.usecases.search.FindNearestAddress;
import de.myheatplan.usecases.search.HeatSupplyTiles;
import de.myheatplan.usecases.search.NearestAddressDistance;
import de.myheatplan.usecases.search.SearchAddressSettings;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import java.util.stream.Stream;
import org.assertj.core.util.Throwables;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Context test of the search wiring (#72, #71): {@code SearchConfiguration} and {@code SearchProperties} bind the
 * boundary tolerance from {@code myheatplan.search.boundary-tolerance-metres} (10 m in {@code application.yml}) and
 * the address search settings from {@code myheatplan.search.address-similarity-threshold} (0.5) and
 * {@code myheatplan.search.address-result-limit} (20) and
 * {@code myheatplan.search.address-candidate-pool-size} (50, #84); a value outside its
 * range stops the start of the API. The maximum distance of the nearest address comes from
 * {@code myheatplan.search.nearest-address-max-metres} (50 m, #123). The heat
 * supply tiles (#75) need {@code myheatplan.public-base-url}, which has no default.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "myheatplan.public-base-url=https://myheatplan.example")
class SearchConfigurationContextTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Autowired
    private BoundaryTolerance tolerance;

    @Autowired
    private SearchAddressSettings addressSettings;

    @Autowired
    private PublicBaseUrl publicBaseUrl;

    @Autowired
    private HeatSupplyTiles heatSupplyTiles;

    @Autowired
    private HeatSupplyTileController heatSupplyTileController;

    @Test
    void givenDefaultConfiguration_whenTheApiStarts_thenTheBoundaryToleranceIsTenMetres() {
        assertThat(tolerance).isEqualTo(new BoundaryTolerance(10.0));
    }

    @ParameterizedTest(name = "{0} m")
    @ValueSource(strings = {"-1", "51"})
    void givenToleranceOutsideZeroToFiftyMetres_whenTheApiStarts_thenTheStartFails(String metres) {
        assertStartFails("--myheatplan.search.boundary-tolerance-metres=" + metres);
    }

    @Test
    void givenDefaultConfiguration_whenTheApiStarts_thenTheAddressSearchUsesThreshold05Limit20AndPool50() {
        assertThat(addressSettings).isEqualTo(new SearchAddressSettings(0.5, 20, 50));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"0.05", "1.01"})
    void givenAddressSimilarityThresholdOutsideTheRange_whenTheApiStarts_thenTheStartFails(String threshold) {
        assertStartFails("--myheatplan.search.address-similarity-threshold=" + threshold);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"0", "21"})
    void givenAddressResultLimitOutsideOneToTwenty_whenTheApiStarts_thenTheStartFails(String limit) {
        assertStartFails("--myheatplan.search.address-result-limit=" + limit);
    }

    /** #84, decision 3: the default result limit is 20, so 19 is below it. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"19", "201"})
    void givenAddressCandidatePoolSizeOutsideLimitToTwoHundred_whenTheApiStarts_thenTheStartFails(String poolSize) {
        assertStartFails("--myheatplan.search.address-candidate-pool-size=" + poolSize);
    }

    /** #123: the nearest address is found within 50 m by default. */
    @Test
    void givenDefaultConfiguration_whenTheApiStarts_thenTheNearestAddressIsAvailableWithFiftyMetres(
            @Autowired NearestAddressDistance maximum,
            @Autowired FindNearestAddress findNearestAddress,
            @Autowired NearestAddressController controller) {
        assertThat(maximum).isEqualTo(new NearestAddressDistance(50.0));
        assertThat(findNearestAddress).isNotNull();
        assertThat(controller).isNotNull();
    }

    @ParameterizedTest(name = "{0} m")
    @ValueSource(strings = {"0", "-1", "201"})
    void givenNearestAddressDistanceOutsideTheRange_whenTheApiStarts_thenTheStartFails(String metres) {
        assertStartFails("--myheatplan.search.nearest-address-max-metres=" + metres);
    }

    @Test
    void givenPublicAddress_whenTheApiStarts_thenTheHeatSupplyTilesAreAvailable() {
        assertThat(publicBaseUrl).isEqualTo(new PublicBaseUrl("https://myheatplan.example"));
        assertThat(heatSupplyTiles).isNotNull();
        assertThat(heatSupplyTileController).isNotNull();
    }

    @Test
    void givenNoPublicAddress_whenTheApiStarts_thenTheStartFailsBecauseOfThePublicAddress() {
        assertStartFailsBecauseOfThePublicAddress();
    }

    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = {"", "/heat", "ftp://myheatplan.example"})
    void givenInvalidPublicAddress_whenTheApiStarts_thenTheStartFailsBecauseOfThePublicAddress(String address) {
        assertStartFailsBecauseOfThePublicAddress("--myheatplan.public-base-url=" + address);
    }

    private static void assertStartFails(String setting) {
        assertThatThrownBy(() -> start("--myheatplan.public-base-url=https://myheatplan.example", setting))
                .hasRootCauseInstanceOf(IllegalArgumentException.class);
    }

    /** The error names the bean, class or setting of the public address, so no other cause passes the test. */
    private static void assertStartFailsBecauseOfThePublicAddress(String... settings) {
        assertThatThrownBy(() -> start(settings))
                .hasRootCauseInstanceOf(IllegalArgumentException.class)
                .satisfies(failure ->
                        assertThat(Throwables.getStackTrace(failure)).containsPattern("(?i)public-?base-?url"));
    }

    private static void start(String... settings) {
        String[] datasource = {
            "--spring.datasource.url=" + POSTGIS.getJdbcUrl(),
            "--spring.datasource.username=" + POSTGIS.getUsername(),
            "--spring.datasource.password=" + POSTGIS.getPassword()
        };
        new SpringApplicationBuilder(ApiApplication.class)
                .web(WebApplicationType.NONE)
                .run(Stream.of(datasource, settings).flatMap(Stream::of).toArray(String[]::new))
                .close();
    }
}
