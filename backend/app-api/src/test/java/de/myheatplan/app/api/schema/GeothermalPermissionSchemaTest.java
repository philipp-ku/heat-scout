package de.myheatplan.app.api.schema;

import static de.myheatplan.app.api.schema.SchemaInspector.Column.optional;
import static de.myheatplan.app.api.schema.SchemaInspector.Column.required;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.app.api.ApiApplication;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermissionType;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.stream.Stream;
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
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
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
 * Liquibase changeset {@code 0014-geothermal-permission.sql} of the Berlin geothermal permission (#113, US-305,
 * ADR-0015, ADR-0010): the data set and the kind {@code GEOTHERMAL_PERMISSION} next to all earlier ones, the detail
 * table with its allowed values, cascading deletes, and the rollback with updating again.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "myheatplan.public-base-url=https://myheatplan.example")
class GeothermalPermissionSchemaTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String GEOTHERMAL_CHANGE_SET = "0014-geothermal-permission";
    private static final String LAST_CHANGE_SET_BEFORE_GEOTHERMAL = "0013-berlin-heat-plan-license";
    private static final String DETAIL_TABLE = "geothermal_permission";

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String CHECK_VIOLATION = "23514";

    /** Data set and kind have the same name. */
    private static final String GEOTHERMAL_PERMISSION = "GEOTHERMAL_PERMISSION";

    private static final String BUILDINGS = "BUILDINGS";
    private static final String BUILDING_TYPE = "BUILDING_TYPE";
    private static final String AREA_KEY = "604";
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

    // --- columns and allowed values ---

    @Test
    void givenEmptyDatabase_whenApiStarts_thenTheGeothermalPermissionChangeSetIsApplied() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE + " WHERE id = ?",
                Integer.class,
                GEOTHERMAL_CHANGE_SET);

        assertThat(applied).isEqualTo(1);
    }

    @Test
    void givenMigratedSchema_whenInspectingTheTable_thenItHasTheAgreedColumnsAndOnlyTheTypeIsOptional() {
        assertThat(schema.columns(DETAIL_TABLE))
                .containsExactlyInAnyOrder(required("area_id", "bigint"), optional("permission_type", "text"));
    }

    @Test
    void givenMigratedSchema_whenReadingTheCheckOfTheType_thenItAllowsExactlyTheNamesOfThePermissionTypes() {
        assertThat(schema.allowedValues(DETAIL_TABLE, "permission_type"))
                .containsExactlyInAnyOrderElementsOf(Stream.of(GeothermalPermissionType.values())
                        .map(Enum::name)
                        .toList());
    }

    // --- the changeset replaces the lists of data sets and kinds: the earlier ones stay allowed ---

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {"HEAT_SUPPLY_AREAS", "ADDRESSES", "HEAT_PUMP_POTENTIAL", "BUILDINGS", "GEOTHERMAL_PERMISSION"})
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
                "GEOTHERMAL_PERMISSION"
            })
    void givenANewOrEarlierKind_whenInsertingAnArea_thenItIsAccepted(String kind) {
        long versionId = insertDataVersion(BUILDINGS, "IMPORTING");

        assertThatCode(() -> insertArea(versionId, kind)).doesNotThrowAnyException();
    }

    @Test
    void givenAnUnknownDataSetOrKind_whenInsertingIt_thenItIsRejected() {
        long versionId = insertGeothermalVersion();

        assertRejectedWith(CHECK_VIOLATION, () -> insertDataVersion("GEOTHERMAL", "IMPORTING"));
        assertRejectedWith(CHECK_VIOLATION, () -> insertArea(versionId, "GEOTHERMAL"));
    }

    // --- constraints of the values ---

    @ParameterizedTest(name = "{0}")
    @NullSource
    @EnumSource(GeothermalPermissionType.class)
    void givenAnAllowedOrMissingValue_whenInsertingIt_thenItIsStoredUnchanged(GeothermalPermissionType type) {
        String value = type == null ? null : type.name();

        long areaId = insertAreaWithValue(insertGeothermalVersion(), value);

        assertThat(storedValue(areaId)).isEqualTo(value);
    }

    @ParameterizedTest(name = "[{0}]")
    @ValueSource(strings = {"Gewässer", "PERMITTED", "not_permitted", "UNKNOWN", ""})
    void givenAValueThatIsNotAllowed_whenInsertingIt_thenItIsRejected(String value) {
        long areaId = insertArea(insertGeothermalVersion(), GEOTHERMAL_PERMISSION);

        assertRejectedWith(CHECK_VIOLATION, () -> insertValue(areaId, value));
    }

    @Test
    void givenAValueOfAnArea_whenInsertingASecondOneOfTheArea_thenItIsRejected() {
        long areaId = insertAreaWithValue(insertGeothermalVersion(), "NOT_PERMITTED");

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertValue(areaId, "WATER"));
    }

    @Test
    void givenNoArea_whenInsertingAValue_thenItIsRejected() {
        assertRejectedWith(FOREIGN_KEY_VIOLATION, () -> insertValue(UNKNOWN_AREA_ID, "NOT_PERMITTED"));
    }

    // --- cascade ---

    @Test
    void givenTwoVersions_whenDeletingOne_thenOnlyItsAreasAndValuesAreDeleted() {
        long deletedVersionId = insertGeothermalVersion();
        insertAreaWithValue(deletedVersionId, "NOT_PERMITTED");
        long keptAreaId = insertAreaWithValue(insertGeothermalVersion(), null);

        jdbc.update("DELETE FROM data_version WHERE id = ?", deletedVersionId);

        assertThat(jdbc.queryForList("SELECT id FROM building_check_area", Long.class))
                .containsExactly(keptAreaId);
        assertThat(jdbc.queryForList("SELECT area_id FROM geothermal_permission", Long.class))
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

        rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_GEOTHERMAL));

        assertThat(schema.tableExists(DETAIL_TABLE))
                .as("table after the rollback")
                .isFalse();
        assertThat(jdbc.queryForList("SELECT area_id FROM building_type", Long.class))
                .as("building types after the rollback")
                .containsExactly(buildingAreaId);
        assertThat(schema.allowedValues("data_version", "data_set"))
                .containsExactlyInAnyOrder("HEAT_SUPPLY_AREAS", "ADDRESSES", "HEAT_PUMP_POTENTIAL", "BUILDINGS");
        assertThat(schema.allowedValues("building_check_area", "kind"))
                .containsExactlyInAnyOrder(
                        "HEAT_PUMP_GROUND_SOURCE", "HEAT_PUMP_AIR_SOURCE", "BUILDING_TYPE", "BUILDING_AGE");

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThatCode(() -> insertAreaWithValue(insertGeothermalVersion(), "NOT_PERMITTED"))
                .as("the new data set, kind and table after the update")
                .doesNotThrowAnyException();
    }

    @Test
    void givenAGeothermalVersion_whenRollingBackTheChangeSet_thenItFailsAndTheDataIsKept() throws Exception {
        long areaId = insertAreaWithValue(insertGeothermalVersion(), "NOT_PERMITTED");

        assertThatThrownBy(() -> rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_GEOTHERMAL)))
                .hasStackTraceContaining("data_version_data_set_check");

        assertThat(jdbc.queryForObject("SELECT count(*) FROM data_version", Integer.class))
                .isEqualTo(1);
        assertThat(storedValue(areaId)).isEqualTo("NOT_PERMITTED");
        // Later changesets are rolled back before the failure; the other tests of this class need them again.
        update();
    }

    // --- helpers ---

    private long insertGeothermalVersion() {
        return insertDataVersion(GEOTHERMAL_PERMISSION, "IMPORTING");
    }

    private long insertDataVersion(String dataSet, String status) {
        return jdbc.queryForObject("""
                INSERT INTO data_version (source_id, data_set, status, license_id, license_name, license_url,
                                          data_date, data_date_kind)
                VALUES ('DS-BER-03', ?, ?, 'dl-de/zero-2-0', 'Datenlizenz Deutschland – Zero – Version 2.0',
                        'https://www.govdata.de/dl-de/zero-2-0', DATE '2026-12-25', 'IMPORT_DATE')
                RETURNING id
                """, Long.class, dataSet, status);
    }

    private long insertArea(long dataVersionId, String kind) {
        return jdbc.queryForObject("""
                INSERT INTO building_check_area (data_version_id, city, area_key, kind, geom)
                VALUES (?, 'BERLIN', ?, ?,
                        ST_GeomFromText('MULTIPOLYGON(((13.37 52.51, 13.38 52.51, 13.38 52.52, 13.37 52.51)))', 4326))
                RETURNING id
                """, Long.class, dataVersionId, AREA_KEY, kind);
    }

    private long insertAreaWithValue(long dataVersionId, String value) {
        long areaId = insertArea(dataVersionId, GEOTHERMAL_PERMISSION);
        insertValue(areaId, value);
        return areaId;
    }

    private void insertValue(long areaId, String value) {
        jdbc.update("INSERT INTO geothermal_permission (area_id, permission_type) VALUES (?, ?)", areaId, value);
    }

    private String storedValue(long areaId) {
        return jdbc.queryForObject(
                "SELECT permission_type FROM geothermal_permission WHERE area_id = ?", String.class, areaId);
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

    /** Number of changesets applied after the given one, i.e. 0014 and any later changeset. */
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
