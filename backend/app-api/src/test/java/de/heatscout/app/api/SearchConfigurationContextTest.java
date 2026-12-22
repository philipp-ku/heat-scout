package de.heatscout.app.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.heatscout.adapters.shared.postgis.PostgisContainers;
import de.heatscout.usecases.search.BoundaryTolerance;
import de.heatscout.usecases.search.SearchAddressSettings;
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
 * boundary tolerance from {@code heatscout.search.boundary-tolerance-metres} (10 m in {@code application.yml}) and
 * the address search settings from {@code heatscout.search.address-similarity-threshold} (0.5) and
 * {@code heatscout.search.address-result-limit} (10); a value outside its range stops the start of the API.
 */
@Testcontainers
@SpringBootTest(classes = ApiApplication.class, webEnvironment = WebEnvironment.NONE)
class SearchConfigurationContextTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Autowired
    private BoundaryTolerance tolerance;

    @Autowired
    private SearchAddressSettings addressSettings;

    @Test
    void givenDefaultConfiguration_whenTheApiStarts_thenTheBoundaryToleranceIsTenMetres() {
        assertThat(tolerance).isEqualTo(new BoundaryTolerance(10.0));
    }

    @ParameterizedTest(name = "{0} m")
    @ValueSource(strings = {"-1", "51"})
    void givenToleranceOutsideZeroToFiftyMetres_whenTheApiStarts_thenTheStartFails(String metres) {
        assertStartFails("--heatscout.search.boundary-tolerance-metres=" + metres);
    }

    @Test
    void givenDefaultConfiguration_whenTheApiStarts_thenTheAddressSearchUsesThreshold05AndLimit10() {
        assertThat(addressSettings).isEqualTo(new SearchAddressSettings(0.5, 10));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"0.05", "1.01"})
    void givenAddressSimilarityThresholdOutsideTheRange_whenTheApiStarts_thenTheStartFails(String threshold) {
        assertStartFails("--heatscout.search.address-similarity-threshold=" + threshold);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"0", "21"})
    void givenAddressResultLimitOutsideOneToTwenty_whenTheApiStarts_thenTheStartFails(String limit) {
        assertStartFails("--heatscout.search.address-result-limit=" + limit);
    }

    private static void assertStartFails(String setting) {
        SpringApplicationBuilder api = new SpringApplicationBuilder(ApiApplication.class).web(WebApplicationType.NONE);

        assertThatThrownBy(() -> api.run(
                                "--spring.datasource.url=" + POSTGIS.getJdbcUrl(),
                                "--spring.datasource.username=" + POSTGIS.getUsername(),
                                "--spring.datasource.password=" + POSTGIS.getPassword(),
                                setting)
                        .close())
                .hasRootCauseInstanceOf(IllegalArgumentException.class);
    }
}
