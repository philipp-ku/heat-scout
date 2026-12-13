package de.heatscout.app.api;

import static org.assertj.core.api.Assertions.assertThat;

import de.heatscout.adapters.shared.postgis.PostgisContainers;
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
 * health endpoint reports the application and its database as up. Requires {@code
 * management.endpoint.health.show-components=always}.
 */
@Testcontainers
@SpringBootTest(classes = ApiApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
class ApiApplicationSmokeTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @LocalServerPort
    private int port;

    @Test
    void givenRunningApiWithPostgis_whenRequestingHealth_thenStatusAndDatabaseAreUp()
            throws IOException, InterruptedException {
        HttpResponse<String> response = get("/actuator/health");

        assertThat(response.statusCode()).isEqualTo(200);
        JsonNode health = JsonMapper.builder().build().readTree(response.body());
        assertThat(health.path("status").asString()).isEqualTo("UP");
        assertThat(health.path("components").has("db"))
                .as("health lists the database component")
                .isTrue();
        assertThat(health.path("components").path("db").path("status").asString())
                .isEqualTo("UP");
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
