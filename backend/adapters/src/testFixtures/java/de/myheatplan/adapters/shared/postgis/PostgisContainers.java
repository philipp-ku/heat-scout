package de.myheatplan.adapters.shared.postgis;

import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Single place for the PostGIS Testcontainers setup on the Java side. The image tag must match the
 * {@code db} service in {@code docker-compose.yml}.
 */
public final class PostgisContainers {

    public static final DockerImageName POSTGIS_IMAGE =
            DockerImageName.parse("postgis/postgis:18-3.6").asCompatibleSubstituteFor("postgres");

    private PostgisContainers() {}

    public static PostgreSQLContainer newPostgisContainer() {
        return new PostgreSQLContainer(POSTGIS_IMAGE);
    }
}
