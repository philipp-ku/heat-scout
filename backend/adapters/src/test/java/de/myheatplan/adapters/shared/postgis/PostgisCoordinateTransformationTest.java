package de.myheatplan.adapters.shared.postgis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostGIS integration test (ADR-0005): the extension is available and transforms the source CRS of
 * Berlin (EPSG:25833) and Hamburg (EPSG:25832) to EPSG:4326 as PROJ does. Plain JDBC, no Spring.
 */
@Testcontainers
class PostgisCoordinateTransformationTest {

    private static final double TOLERANCE_DEGREES = 1e-7;

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Test
    void givenPostgisContainer_whenQueryingVersion_thenPostgisExtensionIsAvailable() throws SQLException {
        try (Connection connection = connect();
                PreparedStatement statement = connection.prepareStatement("SELECT PostGIS_Version()");
                ResultSet result = statement.executeQuery()) {
            assertThat(result.next()).isTrue();
            assertThat(result.getString(1)).isNotBlank();
        }
    }

    /**
     * Reference values computed independently with PROJ on 2026-12-13:
     *
     * <pre>
     * pyproj 3.8.0, PROJ 9.8.1
     * Transformer.from_crs(source_srid, 4326, always_xy=True).transform(easting, northing)
     * </pre>
     */
    static Stream<Arguments> referencePoints() {
        return Stream.of(
                Arguments.of("Berlin", 25833, 390000.0, 5819000.0, 13.379142551154517, 52.51000874411442),
                Arguments.of("Hamburg", 25832, 566000.0, 5934000.0, 9.996191674290971, 53.55073812999071));
    }

    @ParameterizedTest(name = "{0}: EPSG:{1} ({2}, {3}) -> EPSG:4326 ({4}, {5})")
    @MethodSource("referencePoints")
    void givenSourceCrsPoint_whenTransformingTo4326_thenMatchesProjReference(
            String city,
            int sourceSrid,
            double easting,
            double northing,
            double expectedLongitude,
            double expectedLatitude)
            throws SQLException {
        String sql = """
                SELECT ST_X(point), ST_Y(point)
                FROM (SELECT ST_Transform(ST_SetSRID(ST_MakePoint(?, ?), ?), 4326) AS point) AS transformed
                """;
        try (Connection connection = connect();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setDouble(1, easting);
            statement.setDouble(2, northing);
            statement.setInt(3, sourceSrid);
            try (ResultSet result = statement.executeQuery()) {
                assertThat(result.next()).isTrue();
                assertThat(result.getDouble(1))
                        .as(city + " longitude")
                        .isCloseTo(expectedLongitude, within(TOLERANCE_DEGREES));
                assertThat(result.getDouble(2))
                        .as(city + " latitude")
                        .isCloseTo(expectedLatitude, within(TOLERANCE_DEGREES));
            }
        }
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
    }
}
