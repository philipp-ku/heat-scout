package de.myheatplan.app.api.schema;

import static de.myheatplan.app.api.schema.SchemaInspector.Column.optional;
import static de.myheatplan.app.api.schema.SchemaInspector.Column.required;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.app.api.ApiApplication;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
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
 * Liquibase changeset {@code 0019-solar-roof-side.sql} (#192, US-308, ADR-0017, ADR-0010): the table of the roof sides
 * with the same rules as {@link RoofSide}, cascading deletes, stored buildings that survive the migration without a new
 * import, and the rollback.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "myheatplan.public-base-url=https://myheatplan.example")
class SolarRoofSideSchemaTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String CHANGE_SET = "0019-solar-roof-side";
    private static final String TABLE = "solar_roof_side";
    private static final String NOT_NULL_VIOLATION = "23502";
    private static final String FOREIGN_KEY_VIOLATION = "23503";
    private static final String UNIQUE_VIOLATION = "23505";
    private static final String CHECK_VIOLATION = "23514";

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
    void givenEmptyDatabase_whenApiStarts_thenTheChangeSetIsAppliedOnce() {
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE + " WHERE id = ?",
                        Integer.class,
                        CHANGE_SET))
                .isEqualTo(1);
    }

    /** Criterion 2: there is no geometry. */
    @Test
    void givenMigratedSchema_whenInspectingTheTable_thenItHasTheAgreedColumnsAndOnlyTheDirectionIsOptional() {
        assertThat(schema.columns(TABLE))
                .containsExactlyInAnyOrder(
                        required("area_id", "bigint"),
                        required("position", "smallint"),
                        required("peak_power_kw", "double precision"),
                        required("yield_kwh_per_kw", "double precision"),
                        required("slope_degrees", "double precision"),
                        optional("direction_degrees", "double precision"));
    }

    // --- constraints of the values ---

    @ParameterizedTest(name = "slope {0}, direction {1}")
    @CsvSource({"0.0,", "9.99,", "10.0, 180.0", "90.0, 180.0", "35.0, 0.0", "35.0, 359.99"})
    void givenAValidSide_whenInsertingIt_thenItIsStoredUnchanged(Double slope, Double direction) {
        long areaId = insertBuilding("1");

        insertSide(areaId, 0, 5.5, 900.0, slope, direction);

        assertThat(jdbc.queryForMap("SELECT * FROM solar_roof_side WHERE area_id = ?", areaId))
                .containsEntry("peak_power_kw", 5.5)
                .containsEntry("yield_kwh_per_kw", 900.0)
                .containsEntry("slope_degrees", slope)
                .containsEntry("direction_degrees", direction);
    }

    @ParameterizedTest(name = "power {0}, yield {1}, slope {2}, direction {3}")
    @CsvSource({
        "0.0, 900.0, 35.0, 180.0",
        "-0.1, 900.0, 35.0, 180.0",
        "NaN, 900.0, 35.0, 180.0",
        "Infinity, 900.0, 35.0, 180.0",
        "5.5, 0.0, 35.0, 180.0",
        "5.5, -0.1, 35.0, 180.0",
        "5.5, NaN, 35.0, 180.0",
        "5.5, Infinity, 35.0, 180.0",
        "5.5, 900.0, -0.1,",
        "5.5, 900.0, 90.1, 180.0",
        "5.5, 900.0, NaN, 180.0",
        "5.5, 900.0, Infinity, 180.0",
        "5.5, 900.0, 35.0, -0.1",
        "5.5, 900.0, 35.0, 360.0",
        "5.5, 900.0, 35.0, NaN",
        "5.5, 900.0, 35.0, Infinity",
        "5.5, 900.0, 9.99, 180.0",
        "5.5, 900.0, 10.0,"
    })
    void givenASideThatTheDomainRejects_whenInsertingIt_thenItIsRejected(
            Double power, Double kilowattHours, Double slope, Double direction) {
        long areaId = insertBuilding("1");

        assertRejectedWith(CHECK_VIOLATION, () -> insertSide(areaId, 0, power, kilowattHours, slope, direction));
    }

    @ParameterizedTest(name = "power {0}, yield {1}, slope {2}")
    @CsvSource({", 900.0, 35.0", "5.5, , 35.0", "5.5, 900.0,"})
    void givenAMissingValue_whenInsertingTheSide_thenItIsRejected(Double power, Double kilowattHours, Double slope) {
        long areaId = insertBuilding("1");

        assertRejectedWith(NOT_NULL_VIOLATION, () -> insertSide(areaId, 0, power, kilowattHours, slope, 180.0));
    }

    // --- position ---

    @Test
    void givenSeveralSidesOfTwoBuildings_whenInsertingThem_thenAPositionIsUniquePerBuildingAndNotNegative() {
        long first = insertBuilding("1");
        long second = insertBuilding("2");
        insertSide(first, 0);
        insertSide(first, 1);
        insertSide(second, 0);

        assertRejectedWith(UNIQUE_VIOLATION, () -> insertSide(first, 1));
        assertRejectedWith(CHECK_VIOLATION, () -> insertSide(first, -1));
        assertThat(sideCount()).isEqualTo(3);
    }

    // --- building ---

    @Test
    void givenAnAreaWithoutASolarPotential_whenInsertingASide_thenItIsRejected() {
        long areaId = insertArea("1");

        assertRejectedWith(FOREIGN_KEY_VIOLATION, () -> insertSide(areaId, 0));
    }

    @Test
    void givenTwoVersionsWithSides_whenDeletingOne_thenOnlyItsSidesAreDeleted() {
        long deleted = insertBuilding("1");
        long kept = insertBuilding("2");
        insertSide(deleted, 0);
        insertSide(deleted, 1);
        insertSide(kept, 0);

        jdbc.update(
                "DELETE FROM data_version WHERE id = (SELECT data_version_id FROM building_check_area WHERE id = ?)",
                deleted);

        assertThat(jdbc.queryForList("SELECT area_id FROM solar_roof_side", Long.class))
                .containsExactly(kept);
    }

    // --- migration and rollback, ADR-0010 ---

    @Test
    void givenStoredBuildingsOfTheOldSchema_whenMigrating_thenTheyKeepTheirValuesAndCanGetSides() throws Exception {
        int appliedChangeSets = schema.appliedChangeSetCount();
        rollback(changeSetsFromRoofSidesOn());
        long areaId = insertBuilding("1");

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(storedPowers()).containsExactly(12.5);
        assertThat(sideCount()).isZero();
        assertThatCode(() -> insertSide(areaId, 0)).doesNotThrowAnyException();
    }

    @Test
    void givenABuildingWithASide_whenRollingBack_thenTheTableIsGoneAndTheBuildingIsKept() throws Exception {
        insertSide(insertBuilding("1"), 0);

        rollback(changeSetsFromRoofSidesOn());

        assertThat(schema.tableExists(TABLE)).isFalse();
        assertThat(storedPowers()).containsExactly(12.5);

        // The other tests of this class need the table again.
        update();

        assertThat(schema.tableExists(TABLE)).isTrue();
    }

    // --- helpers ---

    private int sideCount() {
        return jdbc.queryForObject("SELECT count(*) FROM solar_roof_side", Integer.class);
    }

    private List<Double> storedPowers() {
        return jdbc.queryForList("SELECT peak_power_kw FROM solar_potential", Double.class);
    }

    /** A building with 12.5 kWp in a solar version of its own. */
    private long insertBuilding(String areaKey) {
        long areaId = insertArea(areaKey);
        jdbc.update("INSERT INTO solar_potential (area_id, peak_power_kw) VALUES (?, 12.5)", areaId);
        return areaId;
    }

    private long insertArea(String areaKey) {
        return jdbc.queryForObject("""
                WITH version AS (
                    INSERT INTO data_version (source_id, data_set, status, license_id, license_name, license_url,
                                              attribution_text, data_date, data_date_kind)
                    VALUES ('DS-HH-06', 'SOLAR_POTENTIAL', 'IMPORTING', 'dl-de/by-2-0',
                            'Datenlizenz Deutschland – Namensnennung – Version 2.0',
                            'https://www.govdata.de/dl-de/by-2-0',
                            'Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)',
                            DATE '2026-12-26', 'IMPORT_DATE')
                    RETURNING id)
                INSERT INTO building_check_area (data_version_id, city, area_key, kind, geom)
                SELECT id, 'HAMBURG', ?, 'SOLAR_POTENTIAL',
                       ST_GeomFromText('MULTIPOLYGON(((9.99 53.55, 10.0 53.55, 10.0 53.56, 9.99 53.55)))', 4326)
                FROM version
                RETURNING id
                """, Long.class, areaKey);
    }

    private void insertSide(long areaId, int position) {
        insertSide(areaId, position, 5.5, 900.0, 35.0, 180.0);
    }

    private void insertSide(
            long areaId, int position, Double power, Double kilowattHours, Double slope, Double direction) {
        jdbc.update("""
                INSERT INTO solar_roof_side (area_id, position, peak_power_kw, yield_kwh_per_kw, slope_degrees,
                                             direction_degrees)
                VALUES (?, ?, ?, ?, ?, ?)
                """, areaId, position, power, kilowattHours, slope, direction);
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

    /** Number of applied changesets from 0019 on, i.e. 0019 and any later changeset. */
    private int changeSetsFromRoofSidesOn() {
        Integer count = jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE orderexecuted >= (SELECT orderexecuted FROM " + SchemaInspector.CHANGELOG_TABLE
                        + " WHERE id = ?)",
                Integer.class,
                CHANGE_SET);
        assertThat(count).as("changesets from %s on", CHANGE_SET).isPositive();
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
