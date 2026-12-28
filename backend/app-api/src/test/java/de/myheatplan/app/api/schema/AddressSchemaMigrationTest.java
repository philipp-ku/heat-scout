package de.myheatplan.app.api.schema;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.app.api.ApiApplication;
import java.sql.Connection;
import java.util.Map;
import javax.sql.DataSource;
import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.command.core.RollbackCountCommandStep;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Liquibase changeset {@code 0006-address.sql} of the address index (#69 criterion 2, US-201, ADR-0010, ADR-0005):
 * starting the API creates the {@code pg_trgm} extension and the table {@code address} with a normalised search
 * column, a trigram GIN index for type-ahead search, the unique key per data version and the index for the
 * postcodes of a version (Q-023); the point geometry is stored in EPSG:4326. Rolling the changeset back drops the
 * table and keeps the heat supply schema; updating again restores it. Changeset
 * {@code 0012-address-geography-index.sql} adds the spatial index for the nearest address (#123); its rollback drops
 * only the index.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "myheatplan.public-base-url=https://myheatplan.example")
class AddressSchemaMigrationTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String ADDRESS_CHANGE_SET = "0006-address";
    private static final String LAST_CHANGE_SET_BEFORE_ADDRESS = "0005-data-version-source-metadata";

    /** Changeset that precedes the geography index of the addresses (#123). */
    private static final String LAST_CHANGE_SET_BEFORE_GEOGRAPHY_INDEX = "0011-building-check-area-spatial-indexes";

    private static final String GEOGRAPHY_INDEX = "address_geog_idx";

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    private SchemaInspector schema;

    @BeforeEach
    void setUp() {
        schema = new SchemaInspector(jdbc);
    }

    @Test
    void givenEmptyDatabase_whenApiStarts_thenTheAddressChangeSetIsApplied() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE + " WHERE id = ?",
                Integer.class,
                ADDRESS_CHANGE_SET);

        assertThat(applied).isEqualTo(1);
    }

    @Test
    void givenEmptyDatabase_whenApiStarts_thenThePgTrgmExtensionIsInstalled() {
        Integer extensions =
                jdbc.queryForObject("SELECT count(*) FROM pg_extension WHERE extname = 'pg_trgm'", Integer.class);

        assertThat(extensions).isEqualTo(1);
    }

    @Test
    void givenMigratedSchema_whenInspectingAddress_thenItHasTheAgreedColumns() {
        assertThat(schema.columns("address"))
                .extracting(SchemaInspector.Column::name)
                .containsExactlyInAnyOrder(
                        "id",
                        "data_version_id",
                        "city",
                        "source_key",
                        "street",
                        "house_number",
                        "house_number_suffix",
                        "postcode",
                        "district",
                        "borough",
                        "search_text",
                        "geom");
    }

    @Test
    void givenMigratedSchema_whenInspectingAddress_thenAllColumnsButTheSuffixAreRequired() {
        assertThat(schema.columns("address"))
                .filteredOn(column -> !column.name().equals("house_number_suffix"))
                .isNotEmpty()
                .allSatisfy(column -> assertThat(column.nullable())
                        .as("%s nullable", column.name())
                        .isFalse());
    }

    @Test
    void givenMigratedSchema_whenInspectingGeometryColumns_thenTheAddressGeometryIsAPointInEpsg4326() {
        Map<String, Object> geometryColumn = jdbc.queryForMap("""
                SELECT type, srid FROM geometry_columns
                WHERE f_table_schema = current_schema()
                  AND f_table_name = 'address' AND f_geometry_column = 'geom'
                """);

        assertThat(geometryColumn).containsEntry("type", "POINT").containsEntry("srid", 4326);
    }

    @Test
    void givenMigratedSchema_whenInspectingIndexes_thenTheSearchTextHasATrigramGinIndex() {
        assertThat(schema.indexDefinitions("address"))
                .anyMatch(definition -> definition.contains("USING gin (search_text gin_trgm_ops)"));
    }

    @Test
    void givenMigratedSchema_whenInspectingIndexes_thenTheSourceKeyIsUniquePerDataVersion() {
        assertThat(schema.indexDefinitions("address"))
                .anyMatch(definition -> definition.matches("CREATE UNIQUE INDEX .*\\(data_version_id, source_key\\)"));
    }

    @Test
    void givenMigratedSchema_whenInspectingIndexes_thenThePostcodesOfADataVersionHaveABtreeIndex() {
        assertThat(schema.indexDefinitions("address"))
                .anyMatch(definition -> definition.contains("USING btree (data_version_id, postcode)"));
    }

    /** #123: metric distances on geography use this index. */
    @Test
    void givenMigratedSchema_whenInspectingIndexes_thenTheAddressGeometryHasAGeographyGistIndex() {
        assertThat(schema.indexDefinitions("address"))
                .anyMatch(definition -> definition.contains(GEOGRAPHY_INDEX)
                        && definition.contains("USING gist (((geom)::geography))"));
    }

    @Test
    void givenMigratedDatabase_whenRollingBackTheGeographyIndexChangeSet_thenOnlyTheIndexIsDroppedAndUpdatingAddsIt()
            throws Exception {
        int appliedChangeSets = schema.appliedChangeSetCount();
        assertThat(hasGeographyIndex()).as("index before the rollback").isTrue();

        rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_GEOGRAPHY_INDEX));

        assertThat(schema.tableExists("address"))
                .as("address after the rollback")
                .isTrue();
        assertThat(hasGeographyIndex()).as("index after the rollback").isFalse();

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(hasGeographyIndex()).as("index after the update").isTrue();
    }

    @Test
    void givenMigratedDatabase_whenRollingBackTheAddressChangeSet_thenTheTableIsDroppedAndUpdatingRestoresIt()
            throws Exception {
        int appliedChangeSets = schema.appliedChangeSetCount();
        assertThat(schema.tableExists("address")).isTrue();

        rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_ADDRESS));

        assertThat(schema.tableExists("address")).as("address after rollback").isFalse();
        assertThat(SchemaInspector.HEAT_SUPPLY_TABLES).allMatch(schema::tableExists);

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(schema.tableExists("address"))
                .as("address after updating again")
                .isTrue();
        assertThat(schema.indexDefinitions("address")).anyMatch(definition -> definition.contains("gin_trgm_ops"));
    }

    private boolean hasGeographyIndex() {
        return schema.indexDefinitions("address").stream().anyMatch(definition -> definition.contains(GEOGRAPHY_INDEX));
    }

    /** Number of changesets applied after the given one, i.e. 0006 and any later changeset. */
    private int changeSetsAfter(String changeSetId) {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE orderexecuted > (SELECT orderexecuted FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE id = ?)",
                Integer.class,
                changeSetId);
        assertThat(count).as("changesets after %s", changeSetId).isPositive();
        return count;
    }

    private void rollback(int changeSetCount) throws Exception {
        runLiquibase(new CommandScope(RollbackCountCommandStep.COMMAND_NAME)
                .addArgumentValue(RollbackCountCommandStep.COUNT_ARG, changeSetCount));
    }

    private void update() throws Exception {
        runLiquibase(new CommandScope(UpdateCommandStep.COMMAND_NAME));
    }

    private void runLiquibase(CommandScope command) throws Exception {
        try (Connection connection = dataSource.getConnection();
                Database database = DatabaseFactory.getInstance()
                        .findCorrectDatabaseImplementation(new JdbcConnection(connection))) {
            Scope.child(
                    Map.of(Scope.Attr.resourceAccessor.name(), new ClassLoaderResourceAccessor()),
                    () -> command.addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
                            .addArgumentValue(DatabaseChangelogCommandStep.CHANGELOG_FILE_ARG, MASTER_CHANGELOG)
                            .execute());
        }
    }
}
