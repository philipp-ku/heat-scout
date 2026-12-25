package de.heatscout.app.api.schema;

import static de.heatscout.app.api.schema.SchemaInspector.Column.optional;
import static de.heatscout.app.api.schema.SchemaInspector.Column.required;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.heatscout.adapters.shared.postgis.PostgisContainers;
import de.heatscout.app.api.ApiApplication;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckKind;
import de.heatscout.usecases.importing.DataSet;
import java.sql.Connection;
import java.sql.SQLException;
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
import org.junit.jupiter.params.provider.EnumSource;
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
 * Liquibase changeset {@code 0015-solar-potential.sql} (#146, US-306, ADR-0015, ADR-0010): the data set and the kind
 * {@code SOLAR_POTENTIAL} next to all earlier ones, the detail table with its checks, cascading deletes, and the
 * rollback with updating again.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "heatscout.public-base-url=https://heatscout.example")
class SolarPotentialSchemaTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String SOLAR_CHANGE_SET = "0015-solar-potential";
    private static final String TABLE = "solar_potential";

    private static final String UNIQUE_VIOLATION = "23505";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String CHECK_VIOLATION = "23514";

    private static final String SOLAR_POTENTIAL = "SOLAR_POTENTIAL";
    private static final String BUILDINGS = "BUILDINGS";
    private static final String BUILDING_AGE = "BUILDING_AGE";
    private static final String BUILDING = "1";
    private static final long UNKNOWN_AREA_ID = 999_999L;
    private static final String LINK = "https://solarrechner.berlin.de/solarrechner?g=52.5,%2013.6";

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
    void givenEmptyDatabase_whenApiStarts_thenTheSolarPotentialChangeSetIsApplied() {
        Integer applied = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE + " WHERE id = ?",
                Integer.class,
                SOLAR_CHANGE_SET);

        assertThat(applied).isEqualTo(1);
    }

    @Test
    void givenMigratedSchema_whenInspectingSolarPotential_thenItHasTheAgreedColumnsAndOnlyTheAreaIsRequired() {
        assertThat(schema.columns(TABLE))
                .containsExactlyInAnyOrder(
                        required("area_id", "bigint"),
                        optional("suitable_area_m2", "double precision"),
                        optional("module_count", "integer"),
                        optional("peak_power_kw", "double precision"),
                        optional("monument", "boolean"),
                        optional("calculator_url", "text"));
    }

    // --- data sets and kinds: the new one and all earlier ones ---

    @ParameterizedTest
    @EnumSource(DataSet.class)
    void givenAnyDataSet_whenInsertingAVersionOfIt_thenItIsAccepted(DataSet dataSet) {
        assertThatCode(() -> insertDataVersion(dataSet.name())).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(BuildingCheckKind.class)
    void givenAnyKind_whenInsertingAnAreaOfIt_thenItIsAccepted(BuildingCheckKind kind) {
        long versionId = insertDataVersion(BUILDINGS);

        assertThatCode(() -> insertArea(versionId, BUILDING, kind.name())).doesNotThrowAnyException();
    }

    @Test
    void givenAnUnknownDataSetOrKind_whenInsertingIt_thenItIsRejected() {
        long versionId = insertDataVersion(BUILDINGS);

        assertRejectedWith(CHECK_VIOLATION, () -> insertDataVersion("SOLAR"));
        assertRejectedWith(CHECK_VIOLATION, () -> insertArea(versionId, BUILDING, "SOLAR"));
    }

    // --- constraints of the values ---

    @ParameterizedTest(name = "area {0}, modules {1}, power {2}, monument {3}, link {4}")
    @CsvSource({
        "252.5, 100, 40.0, true, '" + LINK + "'",
        "6.0, 0, 0.0, false, '" + LINK + "'",
        "0.0, 0, 0.0, false,",
        ", , , true, '" + LINK + "'",
        ", , , ,"
    })
    void givenCompleteOrMissingValues_whenInsertingThem_thenTheyAreStoredUnchanged(
            Double area, Integer modules, Double power, Boolean monument, String link) {
        long areaId = insertSolarArea();

        insertPotential(areaId, area, modules, power, monument, link);

        Map<String, Object> stored = jdbc.queryForMap("SELECT * FROM solar_potential WHERE area_id = ?", areaId);
        assertThat(stored)
                .containsEntry("suitable_area_m2", area)
                .containsEntry("module_count", modules)
                .containsEntry("peak_power_kw", power)
                .containsEntry("monument", monument)
                .containsEntry("calculator_url", link);
    }

    @ParameterizedTest(name = "area {0}, modules {1}, power {2}")
    @CsvSource({
        "-0.1, 1, 0.4",
        "2.8, -1, 0.4",
        "2.8, 1, -0.4",
        "NaN, 1, 0.4",
        "Infinity, 1, 0.4",
        "2.8, 1, NaN",
        "2.8, 1, Infinity"
    })
    void givenANegativeOrNotFiniteNumber_whenInsertingIt_thenItIsRejected(Double area, Integer modules, Double power) {
        long areaId = insertSolarArea();

        assertRejectedWith(CHECK_VIOLATION, () -> insertPotential(areaId, area, modules, power, null, null));
    }

    @ParameterizedTest(name = "area {0}, modules {1}, power {2}")
    @CsvSource({", 1, 0.4", "2.8, , 0.4", "2.8, 1, ", "2.8, ,", ", 1,", ", , 0.4"})
    void givenOnlySomeOfTheThreeNumbers_whenInsertingThem_thenTheyAreRejected(
            Double area, Integer modules, Double power) {
        long areaId = insertSolarArea();

        assertRejectedWith(CHECK_VIOLATION, () -> insertPotential(areaId, area, modules, power, true, LINK));
    }

    @Test
    void givenAPotentialOfAnArea_whenInsertingASecondOneOfTheArea_thenItIsRejected() {
        long areaId = insertSolarArea();
        insertPotential(areaId, 252.5, 100, 40.0, false, LINK);

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertPotential(areaId, null, null, null, null, null));
    }

    @Test
    void givenNoArea_whenInsertingAPotential_thenItIsRejected() {
        assertRejectedWith(
                FOREIGN_KEY_VIOLATION, () -> insertPotential(UNKNOWN_AREA_ID, 252.5, 100, 40.0, false, LINK));
    }

    // --- cascade ---

    @Test
    void givenTwoVersionsWithPotentials_whenDeletingOne_thenOnlyItsAreasAndPotentialsAreDeleted() {
        long deletedVersionId = insertDataVersion(SOLAR_POTENTIAL);
        insertPotential(insertArea(deletedVersionId, BUILDING, SOLAR_POTENTIAL), 252.5, 100, 40.0, false, LINK);
        long keptAreaId = insertSolarArea();
        insertPotential(keptAreaId, null, null, null, true, null);

        jdbc.update("DELETE FROM data_version WHERE id = ?", deletedVersionId);

        assertThat(jdbc.queryForList("SELECT id FROM building_check_area", Long.class))
                .containsExactly(keptAreaId);
        assertThat(jdbc.queryForList("SELECT area_id FROM solar_potential", Long.class))
                .containsExactly(keptAreaId);
    }

    // --- rollback and update again, ADR-0010 ---

    @Test
    void givenABuildingsVersion_whenRollingBackTheChangeSet_thenOnlyTheNewSchemaIsGoneAndUpdatingAddsItAgain()
            throws Exception {
        int appliedChangeSets = schema.appliedChangeSetCount();
        long buildingsVersionId = insertDataVersion(BUILDINGS);
        long ageAreaId = insertArea(buildingsVersionId, BUILDING, BUILDING_AGE);
        jdbc.update("INSERT INTO building_age (area_id, age_class) VALUES (?, 'BEFORE_1919')", ageAreaId);
        assertThat(schema.tableExists(TABLE)).as("table before the rollback").isTrue();

        rollback(changeSetsFromSolarPotentialOn());

        assertThat(schema.tableExists(TABLE)).as("table after the rollback").isFalse();
        assertThat(jdbc.queryForList("SELECT area_id FROM building_age", Long.class))
                .as("building age after the rollback")
                .containsExactly(ageAreaId);
        assertRejectedWith(CHECK_VIOLATION, () -> insertDataVersion(SOLAR_POTENTIAL));
        assertRejectedWith(CHECK_VIOLATION, () -> insertArea(buildingsVersionId, BUILDING, SOLAR_POTENTIAL));

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(schema.tableExists(TABLE)).as("table after the update").isTrue();
        assertThatCode(() -> insertPotential(insertSolarArea(), 252.5, 100, 40.0, false, LINK))
                .as("the new data set and kind after the update")
                .doesNotThrowAnyException();
    }

    @Test
    void givenASolarVersion_whenRollingBackTheChangeSet_thenItFailsAndTheDataIsKept() throws Exception {
        long areaId = insertSolarArea();
        insertPotential(areaId, 252.5, 100, 40.0, false, LINK);

        assertThatThrownBy(() -> rollback(changeSetsFromSolarPotentialOn()))
                .hasStackTraceContaining("data_version_data_set_check");

        assertThat(jdbc.queryForList("SELECT area_id FROM solar_potential", Long.class))
                .containsExactly(areaId);
        // Later changesets are rolled back before the failure; the other tests of this class need them again.
        update();
    }

    // --- helpers ---

    /** A building of its own solar version. */
    private long insertSolarArea() {
        return insertArea(insertDataVersion(SOLAR_POTENTIAL), BUILDING, SOLAR_POTENTIAL);
    }

    private long insertDataVersion(String dataSet) {
        return jdbc.queryForObject("""
                INSERT INTO data_version (source_id, data_set, status, license_id, license_name, license_url,
                                          data_date, data_date_kind)
                VALUES ('DS-BER-04', ?, 'IMPORTING', 'dl-de/zero-2-0', 'Datenlizenz Deutschland – Zero – Version 2.0',
                        'https://www.govdata.de/dl-de/zero-2-0', DATE '2026-12-25', 'IMPORT_DATE')
                RETURNING id
                """, Long.class, dataSet);
    }

    private long insertArea(long dataVersionId, String areaKey, String kind) {
        return jdbc.queryForObject("""
                INSERT INTO building_check_area (data_version_id, city, area_key, kind, geom)
                VALUES (?, 'BERLIN', ?, ?,
                        ST_GeomFromText('MULTIPOLYGON(((13.37 52.51, 13.38 52.51, 13.38 52.52, 13.37 52.51)))', 4326))
                RETURNING id
                """, Long.class, dataVersionId, areaKey, kind);
    }

    private void insertPotential(
            long areaId, Double area, Integer modules, Double power, Boolean monument, String link) {
        jdbc.update("""
                INSERT INTO solar_potential (area_id, suitable_area_m2, module_count, peak_power_kw, monument,
                                             calculator_url)
                VALUES (?, ?, ?, ?, ?, ?)
                """, areaId, area, modules, power, monument, link);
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

    /** Number of applied changesets from 0015 on, i.e. 0015 and any later changeset. */
    private int changeSetsFromSolarPotentialOn() {
        List<Integer> count = jdbc.queryForList(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE orderexecuted >= (SELECT orderexecuted FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE id = ?)",
                Integer.class,
                SOLAR_CHANGE_SET);
        assertThat(count.getFirst())
                .as("changesets from %s on", SOLAR_CHANGE_SET)
                .isPositive();
        return count.getFirst();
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
