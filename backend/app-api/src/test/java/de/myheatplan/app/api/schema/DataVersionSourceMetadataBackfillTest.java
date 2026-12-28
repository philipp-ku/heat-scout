package de.myheatplan.app.api.schema;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.myheatplan.adapters.importing.berlin.BerlinHeatSupplyAreaSource;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.domain.shared.License;
import de.myheatplan.usecases.importing.SourceDescription;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import liquibase.Scope;
import liquibase.command.CommandScope;
import liquibase.command.core.UpdateCommandStep;
import liquibase.command.core.UpdateCountCommandStep;
import liquibase.command.core.helpers.DatabaseChangelogCommandStep;
import liquibase.command.core.helpers.DbUrlConnectionArgumentsCommandStep;
import liquibase.database.Database;
import liquibase.database.DatabaseFactory;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Migration of existing data versions to the source metadata of #52 (ADR-0010): a database migrated up
 * to changeset 0004 with Berlin data versions and areas is updated to the current changelog; the
 * versions hold the license and attribution of the Berlin source (backfilled by 0005, corrected by 0013, #130) and the
 * creation date in Europe/Berlin as import date, and no version, area or statement is lost. Runs Liquibase directly
 * without Spring, so the API does not migrate the database to the latest changeset at startup.
 */
@Testcontainers
class DataVersionSourceMetadataBackfillTest {

    private static final String MASTER_CHANGELOG = "db/changelog/db.changelog-master.yaml";
    private static final List<String> CHANGE_SETS_BEFORE_SOURCE_METADATA =
            List.of("0001-postgis-extension", "0002-data-version", "0003-heat-supply-area", "0004-supply-statement");

    private static final String BERLIN_SOURCE = "DS-BER-01";
    private static final String MULTI_POLYGON_4326 =
            "MULTIPOLYGON(((13.30 52.50, 13.31 52.50, 13.31 52.51, 13.30 52.50)))";
    /** 23:30 UTC on New Year's Eve is already 2027-01-01 in Berlin (UTC+1). */
    private static final OffsetDateTime ACTIVE_CREATED_AT = OffsetDateTime.parse("2026-12-31T23:30:00Z");

    private static final OffsetDateTime ACTIVE_ACTIVATED_AT = OffsetDateTime.parse("2026-12-31T23:45:00Z");
    /** 22:30 UTC in summer is 00:30 of the next day in Berlin (UTC+2). */
    private static final OffsetDateTime SUPERSEDED_CREATED_AT = OffsetDateTime.parse("2026-07-01T22:30:00Z");

    private static final OffsetDateTime SUPERSEDED_ACTIVATED_AT = OffsetDateTime.parse("2026-07-01T22:40:00Z");

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static JdbcTemplate jdbc;
    private static long activeVersionId;
    private static long supersededVersionId;
    private static long areaId;

    @BeforeAll
    static void migrateUpToChangeSet0004InsertDataAndUpdateToTheLatestChangeSet() throws Exception {
        DataSource dataSource =
                new DriverManagerDataSource(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
        jdbc = new JdbcTemplate(dataSource);

        runLiquibase(new CommandScope(UpdateCountCommandStep.COMMAND_NAME)
                .addArgumentValue(UpdateCountCommandStep.COUNT_ARG, CHANGE_SETS_BEFORE_SOURCE_METADATA.size()));
        assertThat(jdbc.queryForList(
                        "SELECT id FROM " + SchemaInspector.CHANGELOG_TABLE + " ORDER BY orderexecuted", String.class))
                .as("changesets applied before the data was inserted")
                .isEqualTo(CHANGE_SETS_BEFORE_SOURCE_METADATA);

        supersededVersionId = insertDataVersion("SUPERSEDED", SUPERSEDED_CREATED_AT, SUPERSEDED_ACTIVATED_AT);
        activeVersionId = insertDataVersion("ACTIVE", ACTIVE_CREATED_AT, ACTIVE_ACTIVATED_AT);
        areaId = insertArea(activeVersionId, "0100980021000400");
        insertStatement(areaId);

        runLiquibase(new CommandScope(UpdateCommandStep.COMMAND_NAME));
    }

    @Test
    void givenBerlinVersionsCreatedBefore0005_whenMigrated_thenTheyHoldTheLicenseAndAttributionOfTheBerlinSource() {
        assertThat(jdbc.query(
                        """
                        SELECT id, license_id, license_name, license_url, attribution_text
                        FROM data_version ORDER BY id
                        """,
                        (rs, rowNum) -> tuple(
                                rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5))))
                .containsExactly(licenseRow(supersededVersionId), licenseRow(activeVersionId));
    }

    @Test
    void givenBerlinVersionsCreatedBefore0005_whenMigrated_thenTheirCreationDateInBerlinIsStoredAsImportDate() {
        assertThat(jdbc.query(
                        "SELECT id, data_date, data_date_kind FROM data_version ORDER BY id",
                        (rs, rowNum) -> tuple(rs.getLong(1), rs.getObject(2, LocalDate.class), rs.getString(3))))
                .containsExactly(
                        tuple(supersededVersionId, LocalDate.of(2026, 7, 2), "IMPORT_DATE"),
                        tuple(activeVersionId, LocalDate.of(2027, 1, 1), "IMPORT_DATE"));
    }

    @Test
    void givenBerlinVersionsCreatedBefore0005_whenMigrated_thenTheirExistingColumnsAreUnchanged() {
        assertThat(jdbc.query(
                        "SELECT id, source_id, status, created_at, activated_at FROM data_version ORDER BY id",
                        (rs, rowNum) -> tuple(
                                rs.getLong(1),
                                rs.getString(2),
                                rs.getString(3),
                                rs.getObject(4, OffsetDateTime.class).toInstant(),
                                rs.getObject(5, OffsetDateTime.class).toInstant())))
                .containsExactly(
                        tuple(
                                supersededVersionId,
                                BERLIN_SOURCE,
                                "SUPERSEDED",
                                SUPERSEDED_CREATED_AT.toInstant(),
                                SUPERSEDED_ACTIVATED_AT.toInstant()),
                        tuple(
                                activeVersionId,
                                BERLIN_SOURCE,
                                "ACTIVE",
                                ACTIVE_CREATED_AT.toInstant(),
                                ACTIVE_ACTIVATED_AT.toInstant()));
    }

    @Test
    void givenAnAreaWithAStatementCreatedBefore0005_whenMigrated_thenItStillReferencesItsVersionAndKeepsItsStatement() {
        assertThat(jdbc.query(
                        "SELECT id, data_version_id, area_key FROM heat_supply_area",
                        (rs, rowNum) -> tuple(rs.getLong(1), rs.getLong(2), rs.getString(3))))
                .containsExactly(tuple(areaId, activeVersionId, "0100980021000400"));
        assertThat(jdbc.queryForList("SELECT area_id FROM supply_statement", Long.class))
                .containsExactly(areaId);
    }

    private static Tuple licenseRow(long versionId) {
        SourceDescription berlin = BerlinHeatSupplyAreaSource.DESCRIPTION;
        License license = berlin.license();
        return tuple(
                versionId,
                license.id(),
                license.name(),
                license.url().toString(),
                berlin.attributionText().orElse(null));
    }

    private static long insertDataVersion(String status, OffsetDateTime createdAt, OffsetDateTime activatedAt) {
        return jdbc.queryForObject("""
                INSERT INTO data_version (source_id, status, created_at, activated_at)
                VALUES (?, ?, ?, ?) RETURNING id
                """, Long.class, BERLIN_SOURCE, status, createdAt, activatedAt);
    }

    private static long insertArea(long dataVersionId, String areaKey) {
        return jdbc.queryForObject("""
                INSERT INTO heat_supply_area (data_version_id, city, area_key, geom)
                VALUES (?, 'BERLIN', ?, ST_GeomFromText(?, 4326)) RETURNING id
                """, Long.class, dataVersionId, areaKey, MULTI_POLYGON_4326);
    }

    private static void insertStatement(long statementAreaId) {
        jdbc.update("""
                INSERT INTO supply_statement (area_id, kind, reference_year, category)
                VALUES (?, 'BASE_YEAR', 2030, 'HEAT_NETWORK_PLANNED')
                """, statementAreaId);
    }

    private static void runLiquibase(CommandScope command) throws Exception {
        try (Connection connection = connect();
                Database database = DatabaseFactory.getInstance()
                        .findCorrectDatabaseImplementation(new JdbcConnection(connection))) {
            Scope.child(
                    Map.of(Scope.Attr.resourceAccessor.name(), new ClassLoaderResourceAccessor()),
                    () -> command.addArgumentValue(DbUrlConnectionArgumentsCommandStep.DATABASE_ARG, database)
                            .addArgumentValue(DatabaseChangelogCommandStep.CHANGELOG_FILE_ARG, MASTER_CHANGELOG)
                            .execute());
        }
    }

    private static Connection connect() throws SQLException {
        return DriverManager.getConnection(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
    }
}
