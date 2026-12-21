package de.heatscout.app.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.heatscout.adapters.shared.postgis.PostgisContainers;
import de.heatscout.usecases.search.BoundaryTolerance;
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
 * Context test of the search wiring (#72): {@code SearchConfiguration} and {@code SearchProperties} bind the
 * boundary tolerance from {@code heatscout.search.boundary-tolerance-metres} (10 m in {@code application.yml}); a
 * tolerance outside 0–50 m stops the start of the API.
 */
@Testcontainers
@SpringBootTest(classes = ApiApplication.class, webEnvironment = WebEnvironment.NONE)
class SearchConfigurationContextTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Autowired
    private BoundaryTolerance tolerance;

    @Test
    void givenDefaultConfiguration_whenTheApiStarts_thenTheBoundaryToleranceIsTenMetres() {
        assertThat(tolerance).isEqualTo(new BoundaryTolerance(10.0));
    }

    @ParameterizedTest(name = "{0} m")
    @ValueSource(strings = {"-1", "51"})
    void givenToleranceOutsideZeroToFiftyMetres_whenTheApiStarts_thenTheStartFails(String metres) {
        SpringApplicationBuilder api = new SpringApplicationBuilder(ApiApplication.class).web(WebApplicationType.NONE);

        assertThatThrownBy(() -> api.run(
                                "--spring.datasource.url=" + POSTGIS.getJdbcUrl(),
                                "--spring.datasource.username=" + POSTGIS.getUsername(),
                                "--spring.datasource.password=" + POSTGIS.getPassword(),
                                "--heatscout.search.boundary-tolerance-metres=" + metres)
                        .close())
                .hasRootCauseInstanceOf(IllegalArgumentException.class);
    }
}
