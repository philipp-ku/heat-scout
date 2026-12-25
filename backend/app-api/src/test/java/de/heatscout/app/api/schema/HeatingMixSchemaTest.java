package de.heatscout.app.api.schema;

import static de.heatscout.app.api.schema.SchemaInspector.Column.optional;
import static de.heatscout.app.api.schema.SchemaInspector.Column.required;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.heatscout.adapters.shared.postgis.PostgisContainers;
import de.heatscout.app.api.ApiApplication;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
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
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Liquibase changeset {@code 0017-heating-mix.sql} of the Hamburg heating mix (#110, US-304, ADR-0015, ADR-0010): the
 * data set and the kind {@code HEATING_MIX} next to all earlier ones, the detail table that holds either all five
 * shares with the sum 100 or none, cascading deletes, and the rollback with updating again.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "heatscout.public-base-url=https://heatscout.example")
class HeatingMixSchemaTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String MIX_CHANGE_SET = "0017-heating-mix";
    private static final String LAST_CHANGE_SET_BEFORE_MIX = "0016-ground-source-yield";
    private static final String DETAIL_TABLE = "heating_mix";
    private static final String SHARES_CHECK = "heating_mix_shares_check";

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String CHECK_VIOLATION = "23514";

    /** Data set and kind have the same name. */
    private static final String HEATING_MIX = "HEATING_MIX";

    private static final String BUILDINGS = "BUILDINGS";
    private static final String BUILDING_TYPE = "BUILDING_TYPE";
    private static final String AREA_KEY = "BG17503";
    private static final long UNKNOWN_AREA_ID = 999_999L;

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    private SchemaInspector schema;

    @BeforeEach
    void deleteAllData() {
        schema = new SchemaInspector(jdbc);
        jdbc.execute("TRUNCATE data_version CASCADE");
    }

    // --- columns ---

    @Test
    void givenEmptyDatabase_whenApiStarts_thenTheHeatingMixChangeSetIsApplied() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE + " WHERE id = ?",
                Integer.class,
                MIX_CHANGE_SET);

        assertThat(applied).isEqualTo(1);
    }

    @Test
    void givenMigratedSchema_whenInspectingTheTable_thenItHasTheAreaAndFiveOptionalShares() {
        assertThat(schema.columns(DETAIL_TABLE))
                .containsExactlyInAnyOrder(
                        required("area_id", "bigint"),
                        optional("heat_network_percent", "smallint"),
                        optional("electric_percent", "smallint"),
                        optional("biogenic_percent", "smallint"),
                        optional("fossil_percent", "smallint"),
                        optional("unknown_percent", "smallint"));
    }

    // --- the changeset replaces the lists of data sets and kinds: the earlier ones stay allowed ---

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "HEAT_SUPPLY_AREAS",
                "ADDRESSES",
                "HEAT_PUMP_POTENTIAL",
                "BUILDINGS",
                "GEOTHERMAL_PERMISSION",
                "SOLAR_POTENTIAL",
                "GROUND_SOURCE_YIELD",
                "HEATING_MIX"
            })
    void givenANewOrEarlierDataSet_whenInsertingAVersion_thenItIsAccepted(String dataSet) {
        assertThatCode(() -> insertDataVersion(dataSet, "ACTIVE")).doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "HEAT_PUMP_GROUND_SOURCE",
                "HEAT_PUMP_AIR_SOURCE",
                "BUILDING_TYPE",
                "BUILDING_AGE",
                "GEOTHERMAL_PERMISSION",
                "SOLAR_POTENTIAL",
                "GROUND_SOURCE_YIELD",
                "HEATING_MIX"
            })
    void givenANewOrEarlierKind_whenInsertingAnArea_thenItIsAccepted(String kind) {
        long versionId = insertDataVersion(BUILDINGS, "IMPORTING");

        assertThatCode(() -> insertArea(versionId, kind)).doesNotThrowAnyException();
    }

    @Test
    void givenAnUnknownDataSetOrKind_whenInsertingIt_thenItIsRejected() {
        long versionId = insertMixVersion();

        assertRejectedWith(CHECK_VIOLATION, () -> insertDataVersion("HEATING", "IMPORTING"));
        assertRejectedWith(CHECK_VIOLATION, () -> insertArea(versionId, "HEATING"));
    }

    // --- all five shares with the sum 100, or none ---

    @ParameterizedTest(name = "{0}, {1}, {2}, {3}, {4}")
    @CsvSource({
        "35, 21, 4, 30, 10",
        "100, 0, 0, 0, 0",
        "0, 100, 0, 0, 0",
        "0, 0, 100, 0, 0",
        "0, 0, 0, 100, 0",
        "0, 0, 0, 0, 100",
        ", , , , "
    })
    void givenSharesWithTheSum100OrNone_whenInsertingThem_thenTheyAreStoredUnchanged(
            Integer heatNetwork, Integer electric, Integer biogenic, Integer fossil, Integer unknown) {
        long areaId = insertArea(insertMixVersion(), HEATING_MIX);

        insertShares(areaId, heatNetwork, electric, biogenic, fossil, unknown);

        assertThat(storedShares(areaId)).containsExactly(heatNetwork, electric, biogenic, fossil, unknown);
    }

    /** A comparison with NULL is not false, so a check that only compares the sum would accept these rows. */
    @ParameterizedTest(name = "{0}, {1}, {2}, {3}, {4}")
    @CsvSource({
        ", 0, 0, 0, 100",
        "100, , 0, 0, 0",
        "100, 0, , 0, 0",
        "100, 0, 0, , 0",
        "100, 0, 0, 0, ",
        "100, , , , ",
        ", , , , 100",
        "0, 0, 0, 0, "
    })
    void givenOnlySomeShares_whenInsertingThem_thenTheyAreRejected(
            Integer heatNetwork, Integer electric, Integer biogenic, Integer fossil, Integer unknown) {
        assertSharesRejected(heatNetwork, electric, biogenic, fossil, unknown);
    }

    @ParameterizedTest(name = "{0}, {1}, {2}, {3}, {4}")
    @CsvSource({"0, 21, 0, 77, 1", "0, 21, 0, 79, 1", "0, 0, 0, 0, 0"})
    void givenSharesWithTheSum99Or101Or0_whenInsertingThem_thenTheyAreRejected(
            int heatNetwork, int electric, int biogenic, int fossil, int unknown) {
        assertSharesRejected(heatNetwork, electric, biogenic, fossil, unknown);
    }

    /** The other shares make up for the wrong one, so the sum is 100. */
    @ParameterizedTest(name = "{0}, {1}, {2}, {3}, {4}")
    @CsvSource({
        "-1, 50, 51, 0, 0",
        "50, -1, 51, 0, 0",
        "50, 51, -1, 0, 0",
        "50, 51, 0, -1, 0",
        "50, 51, 0, 0, -1",
        "101, -1, 0, 0, 0",
        "-1, 0, 0, 0, 101"
    })
    void givenAShareOutside0To100_whenInsertingIt_thenItIsRejectedAlthoughTheSumIs100(
            int heatNetwork, int electric, int biogenic, int fossil, int unknown) {
        assertSharesRejected(heatNetwork, electric, biogenic, fossil, unknown);
    }

    // --- keys and cascade ---

    @Test
    void givenSharesOfAnArea_whenInsertingFurtherOnesOfTheArea_thenTheyAreRejected() {
        long areaId = insertAreaWithShares(insertMixVersion());

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertShares(areaId, 100, 0, 0, 0, 0));
    }

    @Test
    void givenNoArea_whenInsertingShares_thenTheyAreRejected() {
        assertRejectedWith(FOREIGN_KEY_VIOLATION, () -> insertShares(UNKNOWN_AREA_ID, 100, 0, 0, 0, 0));
    }

    @Test
    void givenTwoVersions_whenDeletingOne_thenOnlyItsAreasAndSharesAreDeleted() {
        long deletedVersionId = insertMixVersion();
        insertAreaWithShares(deletedVersionId);
        long keptAreaId = insertAreaWithShares(insertMixVersion());

        jdbc.update("DELETE FROM data_version WHERE id = ?", deletedVersionId);

        assertThat(jdbc.queryForList("SELECT id FROM building_check_area", Long.class))
                .containsExactly(keptAreaId);
        assertThat(jdbc.queryForList("SELECT area_id FROM heating_mix", Long.class))
                .containsExactly(keptAreaId);
    }

    // --- rollback and update again, ADR-0010 ---

    @Test
    void givenABuildingsVersion_whenRollingBackTheChangeSet_thenOnlyTheNewSchemaIsGoneAndUpdatingAddsItAgain()
            throws Exception {
        int appliedChangeSets = schema.appliedChangeSetCount();
        long buildingsVersionId = insertDataVersion(BUILDINGS, "ACTIVE");
        long buildingAreaId = insertArea(buildingsVersionId, BUILDING_TYPE);
        jdbc.update("INSERT INTO building_type (area_id, category) VALUES (?, 'DETACHED_HOUSE')", buildingAreaId);
        assertThat(schema.tableExists(DETAIL_TABLE))
                .as("table before the rollback")
                .isTrue();

        rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_MIX));

        assertThat(schema.tableExists(DETAIL_TABLE))
                .as("table after the rollback")
                .isFalse();
        assertThat(jdbc.queryForList("SELECT area_id FROM building_type", Long.class))
                .as("building types after the rollback")
                .containsExactly(buildingAreaId);
        assertThat(schema.allowedValues("data_version", "data_set"))
                .containsExactlyInAnyOrder(
                        "HEAT_SUPPLY_AREAS",
                        "ADDRESSES",
                        "HEAT_PUMP_POTENTIAL",
                        "BUILDINGS",
                        "GEOTHERMAL_PERMISSION",
                        "SOLAR_POTENTIAL",
                        "GROUND_SOURCE_YIELD");
        assertThat(schema.allowedValues("building_check_area", "kind"))
                .containsExactlyInAnyOrder(
                        "HEAT_PUMP_GROUND_SOURCE",
                        "HEAT_PUMP_AIR_SOURCE",
                        "BUILDING_TYPE",
                        "BUILDING_AGE",
                        "GEOTHERMAL_PERMISSION",
                        "SOLAR_POTENTIAL",
                        "GROUND_SOURCE_YIELD");

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThatCode(() -> insertAreaWithShares(insertMixVersion()))
                .as("the new data set, kind and table after the update")
                .doesNotThrowAnyException();
    }

    @Test
    void givenAHeatingMixVersion_whenRollingBackTheChangeSet_thenItFailsAndTheDataIsKept() throws Exception {
        long areaId = insertAreaWithShares(insertMixVersion());

        assertThatThrownBy(() -> rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_MIX)))
                .hasStackTraceContaining("data_version_data_set_check");

        assertThat(jdbc.queryForObject("SELECT count(*) FROM data_version", Integer.class))
                .isEqualTo(1);
        assertThat(storedShares(areaId)).containsExactly(35, 21, 4, 30, 10);
        // Later changesets are rolled back before the failure; the other tests of this class need them again.
        update();
    }

    // --- helpers ---

    private long insertMixVersion() {
        return insertDataVersion(HEATING_MIX, "IMPORTING");
    }

    private long insertDataVersion(String dataSet, String status) {
        return jdbc.queryForObject("""
                INSERT INTO data_version (source_id, data_set, status, license_id, license_name, license_url,
                                          data_date, data_date_kind)
                VALUES ('DS-HH-01', ?, ?, 'dl-de/zero-2-0', 'Datenlizenz Deutschland – Zero – Version 2.0',
                        'https://www.govdata.de/dl-de/zero-2-0', DATE '2026-12-25', 'IMPORT_DATE')
                RETURNING id
                """, Long.class, dataSet, status);
    }

    private long insertArea(long dataVersionId, String kind) {
        return jdbc.queryForObject("""
                INSERT INTO building_check_area (data_version_id, city, area_key, kind, geom)
                VALUES (?, 'HAMBURG', ?, ?,
                        ST_GeomFromText('MULTIPOLYGON(((9.99 53.55, 10.0 53.55, 10.0 53.56, 9.99 53.55)))', 4326))
                RETURNING id
                """, Long.class, dataVersionId, AREA_KEY, kind);
    }

    private long insertAreaWithShares(long dataVersionId) {
        long areaId = insertArea(dataVersionId, HEATING_MIX);
        insertShares(areaId, 35, 21, 4, 30, 10);
        return areaId;
    }

    private void insertShares(
            long areaId, Integer heatNetwork, Integer electric, Integer biogenic, Integer fossil, Integer unknown) {
        jdbc.update(
                "INSERT INTO heating_mix (area_id, heat_network_percent, electric_percent, biogenic_percent,"
                        + " fossil_percent, unknown_percent) VALUES (?, ?, ?, ?, ?, ?)",
                areaId,
                heatNetwork,
                electric,
                biogenic,
                fossil,
                unknown);
    }

    private List<Integer> storedShares(long areaId) {
        return jdbc.queryForObject(
                "SELECT heat_network_percent, electric_percent, biogenic_percent, fossil_percent, unknown_percent"
                        + " FROM heating_mix WHERE area_id = ?",
                (row, rowNumber) -> Arrays.asList(
                        row.getObject(1, Integer.class),
                        row.getObject(2, Integer.class),
                        row.getObject(3, Integer.class),
                        row.getObject(4, Integer.class),
                        row.getObject(5, Integer.class)),
                areaId);
    }

    private void assertSharesRejected(
            Integer heatNetwork, Integer electric, Integer biogenic, Integer fossil, Integer unknown) {
        long areaId = insertArea(insertMixVersion(), HEATING_MIX);
        ThrowingCallable insert = () -> insertShares(areaId, heatNetwork, electric, biogenic, fossil, unknown);

        assertRejectedWith(CHECK_VIOLATION, insert);
        assertThatThrownBy(insert).hasMessageContaining(SHARES_CHECK);
    }

    private static void assertRejectedWith(String expectedSqlState, ThrowingCallable insert) {
        assertThatThrownBy(insert)
                .isInstanceOf(DataAccessException.class)
                .satisfies(exception -> assertThat(sqlStateOf(exception))
                        .as("SQL state of: %s", exception.getMessage())
                        .isEqualTo(expectedSqlState));
    }

    private static String sqlStateOf(Throwable exception) {
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(exception);
        return cause instanceof SQLException sqlException ? sqlException.getSQLState() : null;
    }

    /** Number of changesets applied after the given one, i.e. 0017 and any other changeset after it. */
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
