package de.heatscout.app.api.schema;

import static de.heatscout.app.api.schema.SchemaInspector.Column.optional;
import static de.heatscout.app.api.schema.SchemaInspector.Column.required;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.heatscout.adapters.shared.postgis.PostgisContainers;
import de.heatscout.app.api.ApiApplication;
import de.heatscout.domain.shared.buildingcheck.BuildingAgeClass;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckKind;
import de.heatscout.domain.shared.buildingcheck.BuildingTypeCategory;
import de.heatscout.usecases.importing.DataSet;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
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
import org.junit.jupiter.params.provider.CsvSource;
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
 * Liquibase changeset {@code 0010-building-age-and-type.sql} of the Berlin building layers (#103, US-302, ADR-0015,
 * ADR-0010): the data set {@code BUILDINGS}, the two new kinds of areas, the detail tables of building type and
 * building age with their allowed values, cascading deletes, and the rollback with updating again.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "heatscout.public-base-url=https://heatscout.example")
class BuildingAgeAndTypeSchemaTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String BUILDINGS_CHANGE_SET = "0010-building-age-and-type";
    private static final String LAST_CHANGE_SET_BEFORE_BUILDINGS = "0009-building-check-area";
    private static final List<String> DETAIL_TABLES = List.of("building_type", "building_age");
    private static final List<String> OLDER_BUILDING_CHECK_TABLES =
            List.of("building_check_area", "heat_pump_potential");
    /** A text literal in a constraint definition as PostgreSQL prints it. */
    private static final Pattern TEXT_LITERAL = Pattern.compile("'([^']*)'");

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String CHECK_VIOLATION = "23514";

    private static final String BERLIN_SOURCE = "DS-BER-01";
    private static final String BUILDINGS = "BUILDINGS";
    private static final String HEAT_SUPPLY_AREAS = "HEAT_SUPPLY_AREAS";
    private static final String HEAT_PUMP_POTENTIAL = "HEAT_PUMP_POTENTIAL";
    private static final String BUILDING_TYPE = "BUILDING_TYPE";
    private static final String BUILDING_AGE = "BUILDING_AGE";
    private static final String AIR_SOURCE = "HEAT_PUMP_AIR_SOURCE";
    private static final String BLOCK = "001001";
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
    void givenEmptyDatabase_whenApiStarts_thenTheBuildingAgeAndTypeChangeSetIsApplied() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE + " WHERE id = ?",
                Integer.class,
                BUILDINGS_CHANGE_SET);

        assertThat(applied).isEqualTo(1);
    }

    @Test
    void givenMigratedSchema_whenInspectingBuildingType_thenItHasTheAgreedColumnsAndOnlyTheCategoryIsOptional() {
        assertThat(schema.columns("building_type"))
                .containsExactlyInAnyOrder(required("area_id", "bigint"), optional("category", "text"));
    }

    @Test
    void givenMigratedSchema_whenInspectingBuildingAge_thenItHasTheAgreedColumnsAndOnlyTheAgeClassIsOptional() {
        assertThat(schema.columns("building_age"))
                .containsExactlyInAnyOrder(required("area_id", "bigint"), optional("age_class", "text"));
    }

    // --- allowed values: the checks and the enums name the same values ---

    @Test
    void givenMigratedSchema_whenReadingTheCheckOfBuildingType_thenItAllowsExactlyTheNamesOfTheCategories() {
        assertThat(allowedValues("building_type", "category"))
                .containsExactlyInAnyOrderElementsOf(namesOf(BuildingTypeCategory.values()));
    }

    @Test
    void givenMigratedSchema_whenReadingTheCheckOfBuildingAge_thenItAllowsExactlyTheNamesOfTheAgeClasses() {
        assertThat(allowedValues("building_age", "age_class"))
                .containsExactlyInAnyOrderElementsOf(namesOf(BuildingAgeClass.values()));
    }

    @Test
    void givenMigratedSchema_whenReadingTheCheckOfTheKind_thenItAllowsExactlyTheNamesOfTheKinds() {
        assertThat(allowedValues("building_check_area", "kind"))
                .containsExactlyInAnyOrderElementsOf(namesOf(BuildingCheckKind.values()));
    }

    @Test
    void givenMigratedSchema_whenReadingTheCheckOfTheDataSet_thenItAllowsExactlyTheNamesOfTheDataSets() {
        assertThat(allowedValues("data_version", "data_set"))
                .containsExactlyInAnyOrderElementsOf(namesOf(DataSet.values()));
    }

    // --- data set ---

    @Test
    void givenAnActiveHeatSupplyVersionOfTheSource_whenInsertingActiveBuildingsVersions_thenOnlyOneIsAccepted() {
        insertDataVersion(HEAT_SUPPLY_AREAS, "ACTIVE");

        assertThatCode(() -> insertDataVersion(BUILDINGS, "ACTIVE")).doesNotThrowAnyException();
        assertRejectedWith(UNIQUE_VIOLATION, () -> insertDataVersion(BUILDINGS, "ACTIVE"));
    }

    // --- constraints of the areas ---

    @Test
    void givenAnUnknownKind_whenInsertingAnArea_thenItIsRejected() {
        long versionId = insertBuildingsVersion();

        assertRejectedWith(CHECK_VIOLATION, () -> insertArea(versionId, BLOCK, "BUILDING"));
    }

    @Test
    void givenABlockOfOneKind_whenInsertingItAgain_thenOnlyTheOtherKindIsAccepted() {
        long versionId = insertBuildingsVersion();
        insertArea(versionId, BLOCK, BUILDING_TYPE);

        assertThatCode(() -> insertArea(versionId, BLOCK, BUILDING_AGE)).doesNotThrowAnyException();
        assertRejectedWith(UNIQUE_VIOLATION, () -> insertArea(versionId, BLOCK, BUILDING_TYPE));
    }

    // --- constraints of the values ---

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource({
        "BUILDING_TYPE, LARGE_APARTMENT_BUILDING",
        "BUILDING_TYPE, UNKNOWN",
        "BUILDING_TYPE,",
        "BUILDING_AGE, SINCE_2020",
        "BUILDING_AGE, MIXED",
        "BUILDING_AGE, NO_RESIDENTIAL_BUILDINGS",
        "BUILDING_AGE,"
    })
    void givenAnAllowedOrMissingValue_whenInsertingIt_thenItIsStoredUnchanged(String kind, String value) {
        long areaId = insertArea(insertBuildingsVersion(), BLOCK, kind);

        insertValue(kind, areaId, value);

        assertThat(storedValue(kind, areaId)).isEqualTo(value);
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource({
        "BUILDING_TYPE, MFH",
        "BUILDING_TYPE, MIXED",
        "BUILDING_TYPE, unknown",
        "BUILDING_TYPE, ''",
        "BUILDING_AGE, vor1919",
        "BUILDING_AGE, UNKNOWN",
        "BUILDING_AGE, mixed",
        "BUILDING_AGE, ''"
    })
    void givenAValueThatIsNotAllowed_whenInsertingIt_thenItIsRejected(String kind, String value) {
        long areaId = insertArea(insertBuildingsVersion(), BLOCK, kind);

        assertRejectedWith(CHECK_VIOLATION, () -> insertValue(kind, areaId, value));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"BUILDING_TYPE, DETACHED_HOUSE, TERRACED_HOUSE", "BUILDING_AGE, BEFORE_1919, SINCE_2020"})
    void givenAValueOfAnArea_whenInsertingASecondOneOfTheArea_thenItIsRejected(
            String kind, String value, String secondValue) {
        long areaId = insertArea(insertBuildingsVersion(), BLOCK, kind);
        insertValue(kind, areaId, value);

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertValue(kind, areaId, secondValue));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"BUILDING_TYPE, DETACHED_HOUSE", "BUILDING_AGE, BEFORE_1919"})
    void givenNoArea_whenInsertingAValue_thenItIsRejected(String kind, String value) {
        assertRejectedWith(FOREIGN_KEY_VIOLATION, () -> insertValue(kind, UNKNOWN_AREA_ID, value));
    }

    // --- cascade ---

    @Test
    void givenTwoVersionsWithTypesAndAges_whenDeletingOne_thenOnlyItsAreasAndValuesAreDeleted() {
        long deletedVersionId = insertBuildingsVersion();
        insertAreaWithValue(deletedVersionId, BUILDING_TYPE, "DETACHED_HOUSE");
        insertAreaWithValue(deletedVersionId, BUILDING_AGE, null);
        long keptVersionId = insertBuildingsVersion();
        long keptTypeAreaId = insertAreaWithValue(keptVersionId, BUILDING_TYPE, null);
        long keptAgeAreaId = insertAreaWithValue(keptVersionId, BUILDING_AGE, "BEFORE_1919");

        jdbc.update("DELETE FROM data_version WHERE id = ?", deletedVersionId);

        assertThat(jdbc.queryForList("SELECT id FROM building_check_area", Long.class))
                .containsExactlyInAnyOrder(keptTypeAreaId, keptAgeAreaId);
        assertThat(jdbc.queryForList("SELECT area_id FROM building_type", Long.class))
                .containsExactly(keptTypeAreaId);
        assertThat(jdbc.queryForList("SELECT area_id FROM building_age", Long.class))
                .containsExactly(keptAgeAreaId);
    }

    // --- rollback and update again, ADR-0010 ---

    @Test
    void givenAHeatPumpVersion_whenRollingBackTheChangeSet_thenOnlyTheNewSchemaIsGoneAndUpdatingAddsItAgain()
            throws Exception {
        int appliedChangeSets = schema.appliedChangeSetCount();
        long heatPumpVersionId = insertDataVersion(HEAT_PUMP_POTENTIAL, "ACTIVE");
        long heatPumpAreaId = insertArea(heatPumpVersionId, BLOCK, AIR_SOURCE);
        jdbc.update("INSERT INTO heat_pump_potential (area_id, building_share_percent) VALUES (?, 45)", heatPumpAreaId);
        assertThat(DETAIL_TABLES).as("tables before the rollback").allMatch(schema::tableExists);

        rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_BUILDINGS));

        assertThat(DETAIL_TABLES).as("tables after the rollback").noneMatch(schema::tableExists);
        assertThat(OLDER_BUILDING_CHECK_TABLES).allMatch(schema::tableExists);
        assertThat(jdbc.queryForList("SELECT area_id FROM heat_pump_potential", Long.class))
                .as("heat pump potential after the rollback")
                .containsExactly(heatPumpAreaId);
        assertRejectedWith(CHECK_VIOLATION, () -> insertDataVersion(BUILDINGS, "IMPORTING"));
        assertRejectedWith(CHECK_VIOLATION, () -> insertArea(heatPumpVersionId, BLOCK, BUILDING_TYPE));
        assertRejectedWith(CHECK_VIOLATION, () -> insertArea(heatPumpVersionId, BLOCK, BUILDING_AGE));

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(DETAIL_TABLES).as("tables after the update").allMatch(schema::tableExists);
        assertThatCode(() -> {
                    long versionId = insertBuildingsVersion();
                    insertAreaWithValue(versionId, BUILDING_TYPE, "DETACHED_HOUSE");
                    insertAreaWithValue(versionId, BUILDING_AGE, "BEFORE_1919");
                })
                .as("the new data set and kinds after the update")
                .doesNotThrowAnyException();
    }

    @Test
    void givenABuildingsVersion_whenRollingBackTheChangeSet_thenItFailsAndTheDataIsKept() throws Exception {
        long versionId = insertBuildingsVersion();
        long typeAreaId = insertAreaWithValue(versionId, BUILDING_TYPE, "DETACHED_HOUSE");
        long ageAreaId = insertAreaWithValue(versionId, BUILDING_AGE, "BEFORE_1919");

        assertThatThrownBy(() -> rollback(changeSetsAfter(LAST_CHANGE_SET_BEFORE_BUILDINGS)))
                .hasStackTraceContaining("data_version_data_set_check");

        assertThat(countRows("data_version")).isEqualTo(1);
        assertThat(countRows("building_check_area")).isEqualTo(2);
        assertThat(storedValue(BUILDING_TYPE, typeAreaId)).isEqualTo("DETACHED_HOUSE");
        assertThat(storedValue(BUILDING_AGE, ageAreaId)).isEqualTo("BEFORE_1919");
        // Later changesets are rolled back before the failure; the other tests of this class need them again.
        update();
    }

    // --- helpers ---

    private long insertBuildingsVersion() {
        return insertDataVersion(BUILDINGS, "IMPORTING");
    }

    private long insertDataVersion(String dataSet, String status) {
        return jdbc.queryForObject("""
                INSERT INTO data_version (source_id, data_set, status, license_id, license_name, license_url,
                                          data_date, data_date_kind)
                VALUES (?, ?, ?, 'dl-de/zero-2-0', 'Datenlizenz Deutschland – Zero – Version 2.0',
                        'https://www.govdata.de/dl-de/zero-2-0', DATE '2026-12-24', 'IMPORT_DATE')
                RETURNING id
                """, Long.class, BERLIN_SOURCE, dataSet, status);
    }

    private long insertArea(long dataVersionId, String areaKey, String kind) {
        return jdbc.queryForObject("""
                INSERT INTO building_check_area (data_version_id, city, area_key, kind, geom)
                VALUES (?, 'BERLIN', ?, ?,
                        ST_GeomFromText('MULTIPOLYGON(((13.37 52.51, 13.38 52.51, 13.38 52.52, 13.37 52.51)))', 4326))
                RETURNING id
                """, Long.class, dataVersionId, areaKey, kind);
    }

    private long insertAreaWithValue(long dataVersionId, String kind, String value) {
        long areaId = insertArea(dataVersionId, BLOCK, kind);
        insertValue(kind, areaId, value);
        return areaId;
    }

    private void insertValue(String kind, long areaId, String value) {
        jdbc.update(
                "INSERT INTO " + detailTable(kind) + " (area_id, " + valueColumn(kind) + ") VALUES (?, ?)",
                areaId,
                value);
    }

    private String storedValue(String kind, long areaId) {
        return jdbc.queryForObject(
                "SELECT " + valueColumn(kind) + " FROM " + detailTable(kind) + " WHERE area_id = ?",
                String.class,
                areaId);
    }

    private static String detailTable(String kind) {
        return BUILDING_TYPE.equals(kind) ? "building_type" : "building_age";
    }

    private static String valueColumn(String kind) {
        return BUILDING_TYPE.equals(kind) ? "category" : "age_class";
    }

    private int countRows(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    /** The text literals of the single check constraint on the column. */
    private List<String> allowedValues(String table, String column) {
        String definition = jdbc.queryForObject("""
                SELECT pg_get_constraintdef(c.oid)
                FROM pg_constraint c JOIN pg_attribute a ON a.attrelid = c.conrelid AND c.conkey = ARRAY[a.attnum]
                WHERE c.contype = 'c' AND c.conrelid = to_regclass(?) AND a.attname = ?
                """, String.class, table, column);
        return TEXT_LITERAL
                .matcher(definition)
                .results()
                .map(literal -> literal.group(1))
                .toList();
    }

    private static List<String> namesOf(Enum<?>[] values) {
        return Stream.of(values).map(Enum::name).toList();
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

    /** Number of changesets applied after the given one, i.e. 0010 and any later changeset. */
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
