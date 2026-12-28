package de.myheatplan.app.api;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Smoke test of the API process (ADR-0008): the application context starts against PostGIS and the
 * health endpoint reports the application as up. With the default configuration the actuator only
 * exposes the health endpoint, and the health endpoint shows the overall status to unauthenticated
 * callers without component names (issue #17). The OpenAPI document endpoint is off by default (ADR-0013, #72).
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "myheatplan.public-base-url=https://myheatplan.example")
class ApiApplicationSmokeTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @LocalServerPort
    private int port;

    /**
     * The overall status aggregates all health indicators, including the database indicator, so an
     * {@code UP} status still verifies that PostGIS is reachable, even though no components are shown.
     */
    @Test
    void givenRunningApiWithPostgis_whenRequestingHealth_thenOnlyOverallStatusUpIsReturned()
            throws IOException, InterruptedException {
        HttpResponse<String> response = get("/actuator/health");

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode health = JsonMapper.builder().build().readTree(response.body());
        assertThat(health.propertyNames())
                .as("health contains only the overall status, no component names")
                .containsExactly("status");
        assertThat(health.path("status").asString()).isEqualTo("UP");
    }

    @Test
    void givenRunningApiWithPostgis_whenRequestingDatabaseHealthComponent_thenNotFound()
            throws IOException, InterruptedException {
        HttpResponse<String> response = get("/actuator/health/db");

        assertThat(response.statusCode()).isEqualTo(404);
    }

    @Test
    void givenRunningApiWithPostgis_whenRequestingActuatorEndpointOtherThanHealth_thenNotFound()
            throws IOException, InterruptedException {
        HttpResponse<String> response = get("/actuator/env");

        assertThat(response.statusCode()).isEqualTo(404);
    }

    @Test
    void givenDefaultConfiguration_whenRequestingTheOpenApiDocument_thenNotFound()
            throws IOException, InterruptedException {
        HttpResponse<String> response = get("/v3/api-docs");

        assertThat(response.statusCode()).isEqualTo(404);
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .GET()
                    .build();
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}
