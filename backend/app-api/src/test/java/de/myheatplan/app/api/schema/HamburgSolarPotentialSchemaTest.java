package de.myheatplan.app.api.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.app.api.ApiApplication;
import de.myheatplan.domain.shared.buildingcheck.SolarNote;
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
 * Liquibase changeset {@code 0018-hamburg-solar-potential.sql} (#159, US-306, ADR-0010): the module count is gone, an
 * area may be missing next to a power, the note has known codes only, stored Berlin rows survive the migration without
 * a new import (criterion 9), and the rollback restores the old table.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = "myheatplan.public-base-url=https://myheatplan.example")
class HamburgSolarPotentialSchemaTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final String CHANGE_SET = "0018-hamburg-solar-potential";
    private static final String TABLE = "solar_potential";
    private static final String CHECK_VIOLATION = "23514";
    private static final String CONTRADICTION = "AREA_CONTRADICTS_POWER";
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

    @Test
    void givenEmptyDatabase_whenApiStarts_thenTheChangeSetIsAppliedAndTheModuleCountIsReplacedByTheNote() {
        assertThat(appliedChangeSetsNamed(CHANGE_SET)).isEqualTo(1);
        assertThat(columnNames()).contains("note").doesNotContain("module_count");
    }

    // --- area next to power ---

    /** Criterion 5, and a malformed area next to a usable power. */
    @Test
    void givenAPowerWithoutAnArea_whenInsertingItWithAndWithoutTheNote_thenBothAreStored() {
        long withNote = insertArea("1");
        long withoutNote = insertArea("2");

        insertPotential(withNote, null, 12.5, CONTRADICTION);
        insertPotential(withoutNote, null, 12.5, null);

        assertThat(storedPotentials()).containsExactly("1|-|12.5|" + CONTRADICTION, "2|-|12.5|-");
    }

    // --- note ---

    @ParameterizedTest
    @EnumSource(SolarNote.class)
    void givenAnyNoteOfTheDomain_whenInsertingIt_thenItIsAccepted(SolarNote note) {
        long areaId = insertArea("1");

        assertThatCode(() -> insertPotential(areaId, null, 12.5, note.name())).doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(strings = {"UNKNOWN", "area_contradicts_power", ""})
    void givenAnUnknownNote_whenInsertingIt_thenItIsRejected(String note) {
        long areaId = insertArea("1");

        assertRejectedWith(CHECK_VIOLATION, () -> insertPotential(areaId, null, 12.5, note));
    }

    @ParameterizedTest(name = "area {0}, power {1}")
    @CsvSource({"80.0, 12.5", "0.0, 12.5", ","})
    void givenTheContradictionNote_whenThereIsAnAreaOrNoPower_thenItIsRejected(Double area, Double power) {
        long areaId = insertArea("1");

        assertRejectedWith(CHECK_VIOLATION, () -> insertPotential(areaId, area, power, CONTRADICTION));
    }

    // --- migration of stored Berlin rows, criterion 9 ---

    @Test
    void givenStoredBerlinRowsOfTheOldSchema_whenMigrating_thenTheyKeepTheirValuesAndHaveNoNote() throws Exception {
        int appliedChangeSets = schema.appliedChangeSetCount();
        rollback(changeSetsFromHamburgSolarPotentialOn());
        insertOldPotential(insertArea("1"), 252.5, 100, 40.0);
        insertOldPotential(insertArea("2"), 6.0, 0, 0.0);
        insertOldPotential(insertArea("3"), null, null, null);

        update();

        assertThat(schema.appliedChangeSetCount()).isEqualTo(appliedChangeSets);
        assertThat(storedPotentials()).containsExactly("1|252.5|40|-", "2|6|0|-", "3|-|-|-");
        assertThat(jdbc.queryForList(
                        "SELECT DISTINCT monument || ' ' || calculator_url FROM solar_potential", String.class))
                .containsExactly("true " + LINK);
        assertThat(columnNames()).doesNotContain("module_count");
    }

    // --- rollback, ADR-0010 ---

    @Test
    void givenNoStoredPotentials_whenRollingBack_thenTheOldColumnAndChecksAreBackAndUpdatingAddsTheNewOnesAgain()
            throws Exception {
        rollback(changeSetsFromHamburgSolarPotentialOn());

        assertThat(columnNames()).contains("module_count").doesNotContain("note");
        long areaId = insertArea("1");
        assertRejectedWith(CHECK_VIOLATION, () -> insertOldPotential(areaId, null, 100, 40.0));
        assertRejectedWith(CHECK_VIOLATION, () -> insertOldPotential(areaId, 252.5, null, 40.0));
        assertRejectedWith(CHECK_VIOLATION, () -> insertOldPotential(areaId, 252.5, -1, 40.0));
        assertThatCode(() -> insertOldPotential(areaId, 252.5, 100, 40.0)).doesNotThrowAnyException();

        update();

        assertThat(columnNames()).contains("note").doesNotContain("module_count");
        assertThat(storedPotentials()).containsExactly("1|252.5|40|-");
    }

    /** The old schema needs a module count next to a power, and it is not guessed. */
    @Test
    void givenAStoredPotential_whenRollingBack_thenItFailsAndTheDataIsKept() throws Exception {
        insertPotential(insertArea("1"), 252.5, 40.0, null);
        insertPotential(insertArea("2"), null, 12.5, CONTRADICTION);

        assertThatThrownBy(() -> rollback(changeSetsFromHamburgSolarPotentialOn()))
                .hasStackTraceContaining("solar_potential_capacity_complete_check");

        assertThat(storedPotentials()).containsExactly("1|252.5|40|-", "2|-|12.5|" + CONTRADICTION);
        // Later changesets are rolled back before the failure; the other tests of this class need them again.
        update();
    }

    // --- helpers ---

    private List<String> columnNames() {
        return schema.columns(TABLE).stream().map(SchemaInspector.Column::name).toList();
    }

    /** Every potential as {@code key|area|power|note}, sorted; a missing value is {@code -}. */
    private List<String> storedPotentials() {
        return jdbc.queryForList("""
                SELECT concat_ws('|', a.area_key, coalesce(s.suitable_area_m2::text, '-'),
                                 coalesce(s.peak_power_kw::text, '-'), coalesce(s.note, '-'))
                FROM solar_potential s JOIN building_check_area a ON a.id = s.area_id
                ORDER BY a.area_key
                """, String.class);
    }

    /** A building of its own solar version. */
    private long insertArea(String areaKey) {
        return jdbc.queryForObject("""
                WITH version AS (
                    INSERT INTO data_version (source_id, data_set, status, license_id, license_name, license_url,
                                              data_date, data_date_kind)
                    VALUES ('DS-BER-04', 'SOLAR_POTENTIAL', 'IMPORTING', 'dl-de/zero-2-0',
                            'Datenlizenz Deutschland – Zero – Version 2.0',
                            'https://www.govdata.de/dl-de/zero-2-0', DATE '2026-12-25', 'IMPORT_DATE')
                    RETURNING id)
                INSERT INTO building_check_area (data_version_id, city, area_key, kind, geom)
                SELECT id, 'BERLIN', ?, 'SOLAR_POTENTIAL',
                       ST_GeomFromText('MULTIPOLYGON(((13.37 52.51, 13.38 52.51, 13.38 52.52, 13.37 52.51)))', 4326)
                FROM version
                RETURNING id
                """, Long.class, areaKey);
    }

    private void insertPotential(long areaId, Double area, Double power, String note) {
        jdbc.update(
                "INSERT INTO solar_potential (area_id, suitable_area_m2, peak_power_kw, note) VALUES (?, ?, ?, ?)",
                areaId,
                area,
                power,
                note);
    }

    /** A row of the schema before this changeset. */
    private void insertOldPotential(long areaId, Double area, Integer modules, Double power) {
        jdbc.update("""
                INSERT INTO solar_potential (area_id, suitable_area_m2, module_count, peak_power_kw, monument,
                                             calculator_url)
                VALUES (?, ?, ?, ?, true, ?)
                """, areaId, area, modules, power, LINK);
    }

    private int appliedChangeSetsNamed(String changeSet) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM " + SchemaInspector.CHANGELOG_TABLE + " WHERE id = ?", Integer.class, changeSet);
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

    /** Number of applied changesets from 0018 on, i.e. 0018 and any later changeset. */
    private int changeSetsFromHamburgSolarPotentialOn() {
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
