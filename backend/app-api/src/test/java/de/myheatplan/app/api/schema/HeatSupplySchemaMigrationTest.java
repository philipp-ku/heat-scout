package de.myheatplan.app.api.schema;

import static de.myheatplan.app.api.schema.SchemaInspector.Column.optional;
import static de.myheatplan.app.api.schema.SchemaInspector.Column.required;
import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.app.api.ApiApplication;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Schema migration at API startup (#23, #52, #119, ADR-0010, ADR-0005, ADR-0008): starting the API against an
 * empty PostGIS database applies all Liquibase changesets, and a second start applies nothing.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "myheatplan.public-base-url=https://myheatplan.example")
class HeatSupplySchemaMigrationTest {

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Autowired
    private JdbcTemplate jdbc;

    private SchemaInspector schema;

    @BeforeEach
    void setUp() {
        schema = new SchemaInspector(jdbc);
    }

    @Test
    void givenEmptyDatabase_whenApiStarts_thenChangeSetsAreRecordedAsApplied() {
        assertThat(schema.tableExists(SchemaInspector.CHANGELOG_TABLE))
                .as("Liquibase changelog table exists")
                .isTrue();
        assertThat(schema.appliedChangeSetCount()).isPositive();
    }

    @Test
    void givenEmptyDatabase_whenApiStarts_thenPostgisExtensionIsEnabled() {
        Integer extensions =
                jdbc.queryForObject("SELECT count(*) FROM pg_extension WHERE extname = 'postgis'", Integer.class);

        assertThat(extensions).isEqualTo(1);
    }

    @Test
    void givenEmptyDatabase_whenApiStarts_thenHeatSupplyTablesExist() {
        assertThat(SchemaInspector.HEAT_SUPPLY_TABLES)
                .allSatisfy(table -> assertThat(schema.tableExists(table))
                        .as("table %s exists", table)
                        .isTrue());
    }

    @Test
    void givenMigratedSchema_whenInspectingDataVersion_thenItHasTheAgreedColumns() {
        assertThat(schema.columns("data_version"))
                .containsExactlyInAnyOrder(
                        required("id", "bigint"),
                        required("source_id", "text"),
                        required("data_set", "text"),
                        required("status", "text"),
                        required("created_at", "timestamp with time zone"),
                        optional("activated_at", "timestamp with time zone"),
                        required("license_id", "text"),
                        required("license_name", "text"),
                        required("license_url", "text"),
                        optional("attribution_text", "text"),
                        required("data_date", "date"),
                        required("data_date_kind", "text"));
    }

    @Test
    void givenMigratedSchema_whenInspectingHeatSupplyArea_thenItHasTheAgreedColumns() {
        assertThat(schema.columns("heat_supply_area"))
                .containsExactlyInAnyOrder(
                        required("id", "bigint"),
                        required("data_version_id", "bigint"),
                        required("city", "text"),
                        required("area_key", "text"),
                        required("geom", "USER-DEFINED"));
    }

    @Test
    void givenMigratedSchema_whenInspectingSupplyStatement_thenItHasTheAgreedColumns() {
        assertThat(schema.columns("supply_statement"))
                .containsExactlyInAnyOrder(
                        required("id", "bigint"),
                        required("area_id", "bigint"),
                        required("kind", "text"),
                        required("reference_year", "smallint"),
                        required("category", "text"),
                        optional("qualifier", "text"),
                        optional("expected_from", "smallint"),
                        optional("expected_until", "smallint"),
                        optional("network_kind", "text"));
    }

    @Test
    void givenMigratedSchema_whenInspectingGeometryColumns_thenGeomIsMultiPolygonInEpsg4326() {
        Map<String, Object> geometryColumn = jdbc.queryForMap("""
                SELECT type, srid FROM geometry_columns
                WHERE f_table_schema = current_schema()
                  AND f_table_name = 'heat_supply_area' AND f_geometry_column = 'geom'
                """);

        assertThat(geometryColumn).containsEntry("type", "MULTIPOLYGON").containsEntry("srid", 4326);
    }

    @Test
    void givenMigratedSchema_whenInspectingIndexes_thenGeomHasAGistIndex() {
        assertThat(schema.indexDefinitions("heat_supply_area"))
                .anyMatch(definition -> definition.contains("USING gist (geom)"));
    }

    /** Metric distances with ST_DWithin on geography use this index (#72, decision 6A). */
    @Test
    void givenMigratedSchema_whenInspectingIndexes_thenGeomHasAGistIndexOnItsGeography() {
        assertThat(schema.indexDefinitions("heat_supply_area"))
                .anyMatch(definition -> definition.startsWith("CREATE INDEX heat_supply_area_geog_idx ")
                        && definition.contains("USING gist (((geom)::geography))"));
    }

    @Test
    void givenMigratedSchema_whenInspectingIndexes_thenDataVersionHasAPartialUniqueIndexOnActiveSourceAndDataSet() {
        assertThat(schema.indexDefinitions("data_version"))
                .anyMatch(
                        definition -> definition.matches(
                                "CREATE UNIQUE INDEX data_version_active_data_set_uk .*\\(source_id, data_set\\) WHERE .*'ACTIVE'.*"))
                .noneMatch(definition -> definition.contains("(source_id)"));
    }

    @Test
    void givenMigratedDatabase_whenApiStartsAgain_thenNoChangeSetIsReappliedAndStartupSucceeds() {
        List<String> appliedBefore = schema.appliedChangeSets();

        try (ConfigurableApplicationContext secondStart = startSecondApiInstance()) {
            assertThat(secondStart.isActive()).isTrue();
        }

        assertThat(appliedBefore).isNotEmpty();
        assertThat(schema.appliedChangeSets()).isEqualTo(appliedBefore);
    }

    private static ConfigurableApplicationContext startSecondApiInstance() {
        return new SpringApplicationBuilder(ApiApplication.class)
                .web(WebApplicationType.NONE)
                .run(
                        "--spring.datasource.url=" + POSTGIS.getJdbcUrl(),
                        "--spring.datasource.username=" + POSTGIS.getUsername(),
                        "--spring.datasource.password=" + POSTGIS.getPassword(),
                        "--myheatplan.public-base-url=https://myheatplan.example");
    }
}
