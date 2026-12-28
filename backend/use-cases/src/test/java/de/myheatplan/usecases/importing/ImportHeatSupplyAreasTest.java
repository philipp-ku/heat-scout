package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** Unit test of the import use case with hand-written fakes (#25, #52, #51, #58, #59, ADR-0008). */
class ImportHeatSupplyAreasTest {

    private static final String SOURCE_ID = "DS-BER-01";
    private static final DataSetKey DATA_SET_KEY = new DataSetKey(SOURCE_ID, DataSet.HEAT_SUPPLY_AREAS);
    private static final long VERSION_ID = 42L;
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.HEAT_SUPPLY_AREAS,
            new License(
                    "dl-de/zero-2-0",
                    "Datenlizenz Deutschland – Zero – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/zero-2-0")),
            Optional.empty());
    /** 2026-12-18 11:00 in Berlin. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-18T10:00:00Z"), BERLIN);
    /** The default threshold of 20 %: a run must read at least 80 % of the areas of the active version. */
    private static final MaxAreaDrop MAX_AREA_DROP = new MaxAreaDrop(MaxAreaDrop.DEFAULT_PERCENT);

    private static final SourceReadResult RESULT = new SourceReadResult(
            List.of(fiveYearArea("0100980021000400"), fiveYearArea("0100990071000000")),
            List.of(new SourceAnomaly("0100990071000000", "wvg_2035", "Neue Kategorie")));

    private final RecordingStore store = new RecordingStore();

    // --- #25 criterion 1 and 2: store as a new version and activate after success ---

    @Test
    void given_the_source_returns_areas_when_run_then_a_version_is_begun_stored_and_activated_in_this_order() {
        new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAreas(" + VERSION_ID + ")",
                        "activate(" + VERSION_ID + ")",
                        "deleteOldVersions(" + SOURCE_ID + ")");
        assertThat(store.storedAreas).isEqualTo(RESULT.areas());
    }

    @Test
    void given_the_source_returns_areas_when_run_then_the_summary_describes_the_stored_version() {
        ImportSummary summary =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(summary).isEqualTo(ImportSummary.of(VERSION_ID, RESULT, 0, Optional.empty()));
        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
        assertThat(summary.areaCount()).isEqualTo(2);
        assertThat(summary.statementCount()).isEqualTo(10);
    }

    // --- #25 criterion 3: failures keep the previous version active ---

    @Test
    void given_the_source_fails_when_run_then_the_import_fails_with_that_cause_and_nothing_is_written() {
        HeatSupplySourceException failure = new HeatSupplySourceException("WFS answered HTTP 500");
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceThrowing(failure), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withCause(failure);
        assertThat(store.calls).isEmpty();
    }

    @Test
    void given_the_source_returns_no_areas_when_run_then_the_import_fails_and_nothing_is_written() {
        SourceReadResult empty = new SourceReadResult(List.of(), List.of());
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(empty), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(DATA_SET_KEY.toString())
                .withMessageContaining("no areas")
                .withNoCause();
        assertThat(store.calls).isEmpty();
    }

    @Test
    void given_begin_version_fails_when_run_then_the_import_fails_and_nothing_else_is_called() {
        IllegalStateException failure = new IllegalStateException("database down");
        store.beginVersionFailure = failure;
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withCause(failure);
        assertThat(store.calls).containsExactly("beginVersion(" + SOURCE_ID + ")");
    }

    @Test
    void given_storing_fails_when_run_then_the_version_is_marked_failed_not_activated_and_the_import_fails() {
        IllegalStateException failure = new IllegalStateException("unique constraint violated");
        store.storeAreasFailure = failure;
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withCause(failure);
        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAreas(" + VERSION_ID + ")",
                        "markFailed(" + VERSION_ID + ")");
    }

    @Test
    void given_activating_fails_when_run_then_the_version_is_marked_failed_and_the_import_fails() {
        IllegalStateException failure = new IllegalStateException("version is not importing");
        store.activateFailure = failure;
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withCause(failure);
        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAreas(" + VERSION_ID + ")",
                        "activate(" + VERSION_ID + ")",
                        "markFailed(" + VERSION_ID + ")");
    }

    @Test
    void given_marking_failed_also_fails_when_run_then_the_original_failure_is_the_cause_with_it_suppressed() {
        IllegalStateException failure = new IllegalStateException("unique constraint violated");
        IllegalStateException markFailedFailure = new IllegalStateException("connection lost");
        store.storeAreasFailure = failure;
        store.markFailedFailure = markFailedFailure;
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withCause(failure)
                .satisfies(
                        thrown -> assertThat(thrown.getCause().getSuppressed()).containsExactly(markFailedFailure));
        assertThat(store.calls)
                .contains("markFailed(" + VERSION_ID + ")")
                .doesNotContain("activate(" + VERSION_ID + ")");
    }

    // --- #25 criterion 4: unknown source values in the summary ---

    @Test
    void given_anomalies_with_unknown_values_when_run_then_the_summary_reports_them_distinct_sorted_without_missing() {
        SourceReadResult result = new SourceReadResult(
                List.of(fiveYearArea("0100980021000400")),
                List.of(
                        new SourceAnomaly("0100980021000400", "wvg_2035", "Neue Kategorie"),
                        new SourceAnomaly("0100988021000000", "wvg_2030", "Alte Kategorie"),
                        new SourceAnomaly("0100990071000000", "wvg_2035", "Neue Kategorie"),
                        new SourceAnomaly("0100990071000000", "aa_waermeversorgungsgeb_2045", SourceAnomaly.MISSING)));

        ImportSummary summary =
                new ImportHeatSupplyAreas(sourceReturning(result), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(summary.unknownSourceValues()).containsExactly("Alte Kategorie", "Neue Kategorie");
    }

    // --- #52 criterion 1 and 2: the source metadata and the import date reach the data version ---

    @Test
    void given_a_source_description_when_run_then_the_version_is_begun_with_that_description() {
        new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(store.beganMetadata).isNotNull();
        assertThat(store.beganMetadata.source()).isEqualTo(DESCRIPTION);
    }

    @Test
    void given_a_source_without_data_date_when_run_then_the_clock_date_is_stored_and_marked_as_import_date() {
        new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(store.beganMetadata).isNotNull();
        assertThat(store.beganMetadata.dataDate())
                .isEqualTo(new DataDate(LocalDate.of(2026, 12, 18), DataDateKind.IMPORT_DATE));
    }

    @Test
    void given_a_clock_at_2330_utc_on_new_years_eve_in_berlin_when_run_then_the_import_date_is_new_years_day() {
        Clock newYearsEveLate = Clock.fixed(Instant.parse("2026-12-31T23:30:00Z"), BERLIN);

        new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, newYearsEveLate, MAX_AREA_DROP).run();

        assertThat(store.beganMetadata).isNotNull();
        assertThat(store.beganMetadata.dataDate())
                .isEqualTo(new DataDate(LocalDate.of(2027, 1, 1), DataDateKind.IMPORT_DATE));
    }

    @Test
    void given_a_utc_clock_at_2330_on_new_years_eve_when_run_then_the_import_date_is_taken_in_the_clock_zone() {
        Clock newYearsEveLateUtc = Clock.fixed(Instant.parse("2026-12-31T23:30:00Z"), ZoneOffset.UTC);

        new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, newYearsEveLateUtc, MAX_AREA_DROP).run();

        assertThat(store.beganMetadata).isNotNull();
        assertThat(store.beganMetadata.dataDate())
                .isEqualTo(new DataDate(LocalDate.of(2026, 12, 31), DataDateKind.IMPORT_DATE));
    }

    // --- #51: one import per source at a time (source lock) ---

    @Test
    void given_the_lock_is_free_when_run_then_the_source_is_locked_before_reading_and_unlocked_after_activating() {
        new ImportHeatSupplyAreas(recordingSourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(store.events)
                .containsExactly(
                        "tryLock(" + SOURCE_ID + ")",
                        "read",
                        "countActiveAreas(" + SOURCE_ID + ")",
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAreas(" + VERSION_ID + ")",
                        "activate(" + VERSION_ID + ")",
                        "deleteOldVersions(" + SOURCE_ID + ")",
                        "unlock(" + SOURCE_ID + ")");
    }

    @Test
    void given_another_import_of_the_source_holds_the_lock_when_run_then_it_fails_without_reading_or_writing() {
        store.lockBusy = true;
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(recordingSourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining("another import")
                .withMessageContaining(DATA_SET_KEY.toString())
                .withNoCause();
        assertThat(store.events).containsExactly("tryLock(" + SOURCE_ID + ")");
        assertThat(store.calls).isEmpty();
        assertThat(store.beganMetadata).isNull();
    }

    // --- #57 criterion 2: a failing lock acquisition fails the import ---

    @Test
    void given_acquiring_the_lock_throws_when_run_then_the_import_fails_with_that_cause_without_reading_or_writing() {
        IllegalStateException failure = new IllegalStateException("database unreachable");
        store.tryLockFailure = failure;
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(recordingSourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(DATA_SET_KEY.toString())
                .withCause(failure);
        assertThat(store.events).containsExactly("tryLock(" + SOURCE_ID + ")");
        assertThat(store.calls).isEmpty();
        assertThat(store.beganMetadata).isNull();
    }

    @Test
    void given_the_source_fails_when_run_then_the_lock_is_released() {
        ImportHeatSupplyAreas useCase = new ImportHeatSupplyAreas(
                sourceThrowing(new HeatSupplySourceException("WFS answered HTTP 500")),
                store,
                DESCRIPTION,
                CLOCK,
                MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);
        assertLockedAndReleasedOnce();
    }

    @Test
    void given_the_source_returns_no_areas_when_run_then_the_lock_is_released() {
        ImportHeatSupplyAreas useCase = new ImportHeatSupplyAreas(
                sourceReturning(new SourceReadResult(List.of(), List.of())), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);
        assertLockedAndReleasedOnce();
    }

    @Test
    void given_begin_version_fails_when_run_then_the_lock_is_released() {
        store.beginVersionFailure = new IllegalStateException("database down");
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);
        assertLockedAndReleasedOnce();
    }

    @Test
    void given_storing_fails_when_run_then_the_version_is_marked_failed_before_the_lock_is_released() {
        store.storeAreasFailure = new IllegalStateException("unique constraint violated");
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);
        assertLockedAndReleasedOnce();
        assertThat(store.events).endsWith("markFailed(" + VERSION_ID + ")", "unlock(" + SOURCE_ID + ")");
    }

    @Test
    void given_activating_fails_when_run_then_the_version_is_marked_failed_before_the_lock_is_released() {
        store.activateFailure = new IllegalStateException("version is not importing");
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);
        assertLockedAndReleasedOnce();
        assertThat(store.events).endsWith("markFailed(" + VERSION_ID + ")", "unlock(" + SOURCE_ID + ")");
    }

    @Test
    void given_marking_failed_also_fails_when_run_then_the_lock_is_released() {
        store.storeAreasFailure = new IllegalStateException("unique constraint violated");
        store.markFailedFailure = new IllegalStateException("connection lost");
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);
        assertLockedAndReleasedOnce();
    }

    // --- #58 criterion 1 and 2: old data versions of the source are deleted after activating ---

    @Test
    void given_activating_succeeds_when_run_then_old_versions_of_the_source_are_deleted_before_the_lock_is_released() {
        new ImportHeatSupplyAreas(recordingSourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(store.events)
                .containsSubsequence(
                        "activate(" + VERSION_ID + ")",
                        "deleteOldVersions(" + SOURCE_ID + ")",
                        "unlock(" + SOURCE_ID + ")");
        assertThat(store.events)
                .filteredOn(event -> event.startsWith("deleteOldVersions("))
                .containsExactly("deleteOldVersions(" + SOURCE_ID + ")");
    }

    @Test
    void given_the_store_deletes_four_old_versions_when_run_then_the_summary_carries_the_count_and_no_failure() {
        store.deletedVersionCount = 4;

        ImportSummary summary =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(summary.deletedVersionCount()).isEqualTo(4);
        assertThat(summary.cleanupFailure()).isEmpty();
        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
    }

    @Test
    void given_reading_the_source_fails_when_run_then_no_old_versions_are_deleted() {
        ImportHeatSupplyAreas useCase = new ImportHeatSupplyAreas(
                sourceThrowing(new HeatSupplySourceException("WFS answered HTTP 500")),
                store,
                DESCRIPTION,
                CLOCK,
                MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);
        assertNoOldVersionsDeleted();
    }

    @Test
    void given_storing_fails_when_run_then_no_old_versions_are_deleted() {
        store.storeAreasFailure = new IllegalStateException("unique constraint violated");
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);
        assertNoOldVersionsDeleted();
    }

    @Test
    void given_activating_fails_when_run_then_no_old_versions_are_deleted() {
        store.activateFailure = new IllegalStateException("version is not importing");
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);
        assertNoOldVersionsDeleted();
    }

    // --- #58 criterion 3: a failing cleanup keeps the new version active and the run successful ---

    @Test
    void given_deleting_old_versions_fails_when_run_then_the_summary_reports_the_failure_and_no_deleted_versions() {
        store.deleteOldVersionsFailure = new IllegalStateException("connection lost");

        ImportSummary summary =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
        assertThat(summary.areaCount()).isEqualTo(2);
        assertThat(summary.deletedVersionCount()).isZero();
        assertThat(summary.cleanupFailure())
                .hasValueSatisfying(failure -> assertThat(failure).contains("connection lost"));
    }

    @Test
    void
            given_deleting_old_versions_fails_when_run_then_the_new_version_is_not_marked_failed_and_the_lock_is_released() {
        store.deleteOldVersionsFailure = new IllegalStateException("connection lost");

        new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAreas(" + VERSION_ID + ")",
                        "activate(" + VERSION_ID + ")",
                        "deleteOldVersions(" + SOURCE_ID + ")");
        assertLockedAndReleasedOnce();
    }

    // --- #59 criterion 1: a run with an implausible drop in areas is rejected ---

    @Test
    void
            given_fewer_than_80_percent_of_the_active_areas_when_run_then_the_areas_are_stored_and_the_version_is_marked_failed_not_activated() {
        store.activeAreaCount = OptionalInt.of(3);
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);

        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAreas(" + VERSION_ID + ")",
                        "markFailed(" + VERSION_ID + ")");
        assertThat(store.storedAreas).as("the rejected version keeps its areas").isEqualTo(RESULT.areas());
    }

    @Test
    void given_fewer_than_80_percent_of_the_active_areas_when_run_then_the_failure_names_the_source_and_both_counts() {
        store.activeAreaCount = OptionalInt.of(3);
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(DATA_SET_KEY.toString())
                .withMessageContaining("2 areas")
                .withMessageContaining("3 areas")
                .withMessageContaining("80 %");
    }

    @Test
    void given_fewer_than_80_percent_of_the_active_areas_when_run_then_no_old_versions_are_deleted() {
        store.activeAreaCount = OptionalInt.of(3);
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);
        assertNoOldVersionsDeleted();
    }

    @Test
    void
            given_fewer_than_80_percent_of_the_active_areas_when_run_then_the_version_is_marked_failed_before_the_lock_is_released() {
        store.activeAreaCount = OptionalInt.of(3);
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class).isThrownBy(useCase::run);
        assertLockedAndReleasedOnce();
        assertThat(store.events).endsWith("markFailed(" + VERSION_ID + ")", "unlock(" + SOURCE_ID + ")");
    }

    @Test
    void
            given_an_implausible_drop_and_marking_failed_also_fails_when_run_then_that_failure_is_suppressed_on_the_thrown_one() {
        IllegalStateException markFailedFailure = new IllegalStateException("connection lost");
        store.activeAreaCount = OptionalInt.of(3);
        store.markFailedFailure = markFailedFailure;
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(DATA_SET_KEY.toString())
                .satisfies(thrown -> assertThat(thrown.getSuppressed()).containsExactly(markFailedFailure));
        assertThat(store.calls).doesNotContain("activate(" + VERSION_ID + ")");
        assertLockedAndReleasedOnce();
    }

    // --- #59 criterion 2: at least 80 % of the active areas are activated as before ---

    @Test
    void
            given_exactly_80_percent_of_the_active_areas_when_run_then_the_version_is_activated_and_old_versions_deleted() {
        store.activeAreaCount = OptionalInt.of(10);
        SourceReadResult eightAreas = new SourceReadResult(areas(8), List.of());

        ImportSummary summary =
                new ImportHeatSupplyAreas(sourceReturning(eightAreas), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAreas(" + VERSION_ID + ")",
                        "activate(" + VERSION_ID + ")",
                        "deleteOldVersions(" + SOURCE_ID + ")");
        assertThat(summary.areaCount()).isEqualTo(8);
    }

    // --- #59 criterion 3: no plausibility check on the first import ---

    @Test
    void given_no_active_version_when_run_with_a_single_area_then_the_version_is_activated() {
        store.activeAreaCount = OptionalInt.empty();
        SourceReadResult oneArea = new SourceReadResult(areas(1), List.of());

        ImportSummary summary =
                new ImportHeatSupplyAreas(sourceReturning(oneArea), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAreas(" + VERSION_ID + ")",
                        "activate(" + VERSION_ID + ")",
                        "deleteOldVersions(" + SOURCE_ID + ")");
        assertThat(summary.areaCount()).isEqualTo(1);
    }

    // --- #59: counting the active areas ---

    @Test
    void
            given_the_source_is_locked_when_run_then_the_active_areas_are_counted_once_after_locking_and_before_beginning() {
        store.activeAreaCount = OptionalInt.of(2);

        new ImportHeatSupplyAreas(recordingSourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(store.events)
                .containsSubsequence(
                        "tryLock(" + SOURCE_ID + ")",
                        "countActiveAreas(" + SOURCE_ID + ")",
                        "beginVersion(" + SOURCE_ID + ")");
        assertThat(store.events)
                .filteredOn(event -> event.startsWith("countActiveAreas("))
                .containsExactly("countActiveAreas(" + SOURCE_ID + ")");
    }

    /** #119 criterion 5: the drop check compares with the active version of the same data set. */
    @Test
    void given_a_description_with_a_data_set_when_run_then_the_active_areas_of_this_data_set_are_counted() {
        new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP).run();

        assertThat(store.countedKeys).containsExactly(DATA_SET_KEY);
    }

    @Test
    void given_counting_the_active_areas_fails_when_run_then_the_import_fails_with_that_cause_and_nothing_is_written() {
        IllegalStateException failure = new IllegalStateException("database down");
        store.countActiveAreasFailure = failure;
        ImportHeatSupplyAreas useCase =
                new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, MAX_AREA_DROP);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(DATA_SET_KEY.toString())
                .withCause(failure);
        assertThat(store.calls).isEmpty();
        assertThat(store.beganMetadata).isNull();
        assertLockedAndReleasedOnce();
    }

    // --- constructor ---

    @Test
    void given_a_null_source_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportHeatSupplyAreas(null, store, DESCRIPTION, CLOCK, MAX_AREA_DROP));
    }

    @Test
    void given_a_null_store_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() ->
                        new ImportHeatSupplyAreas(sourceReturning(RESULT), null, DESCRIPTION, CLOCK, MAX_AREA_DROP));
    }

    @Test
    void given_a_null_source_description_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(
                        () -> new ImportHeatSupplyAreas(sourceReturning(RESULT), store, null, CLOCK, MAX_AREA_DROP));
    }

    @Test
    void given_a_null_max_area_drop_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, CLOCK, null));
    }

    @Test
    void given_a_null_clock_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() ->
                        new ImportHeatSupplyAreas(sourceReturning(RESULT), store, DESCRIPTION, null, MAX_AREA_DROP));
    }

    // --- fakes and test data ---

    private static HeatSupplyAreaSource sourceReturning(SourceReadResult result) {
        return () -> result;
    }

    /** A source that records its read in the event list of the store, so the order to the lock is visible. */
    private HeatSupplyAreaSource recordingSourceReturning(SourceReadResult result) {
        return () -> {
            store.events.add("read");
            return result;
        };
    }

    private void assertNoOldVersionsDeleted() {
        assertThat(store.events).noneMatch(event -> event.startsWith("deleteOldVersions("));
    }

    /** The lock of the source was taken first and released exactly once, as the last call to the store. */
    private void assertLockedAndReleasedOnce() {
        assertThat(store.events).startsWith("tryLock(" + SOURCE_ID + ")");
        assertThat(store.events).endsWith("unlock(" + SOURCE_ID + ")");
        assertThat(store.events)
                .filteredOn(event -> event.startsWith("unlock("))
                .hasSize(1);
    }

    private static HeatSupplyAreaSource sourceThrowing(RuntimeException failure) {
        return () -> {
            throw failure;
        };
    }

    /**
     * Records every call in order; each method can be made to fail. {@code calls} holds the data version
     * calls, {@code events} additionally the lock calls ({@code tryLock}, {@code unlock}), the counting of the
     * active areas and reads of a recording source. Without an explicit count there is no active version.
     */
    private static final class RecordingStore implements HeatSupplyAreaStore {

        private final List<String> calls = new ArrayList<>();
        private final List<String> events = new ArrayList<>();
        private final List<DataSetKey> countedKeys = new ArrayList<>();
        private boolean lockBusy;
        private RuntimeException tryLockFailure;
        private List<ImportedArea> storedAreas = List.of();
        private DataVersionMetadata beganMetadata;
        private RuntimeException beginVersionFailure;
        private RuntimeException storeAreasFailure;
        private RuntimeException activateFailure;
        private RuntimeException markFailedFailure;
        private int deletedVersionCount;
        private RuntimeException deleteOldVersionsFailure;
        private OptionalInt activeAreaCount = OptionalInt.empty();
        private RuntimeException countActiveAreasFailure;

        @Override
        public Optional<SourceLock> tryLock(DataSetKey dataSetKey) {
            String sourceId = dataSetKey.sourceId();
            events.add("tryLock(" + sourceId + ")");
            failIfSet(tryLockFailure);
            if (lockBusy) {
                return Optional.empty();
            }
            return Optional.of(() -> events.add("unlock(" + sourceId + ")"));
        }

        /** Reads only, so it is recorded in {@code events} but not in {@code calls}. */
        @Override
        public OptionalInt countActiveAreas(DataSetKey dataSetKey) {
            countedKeys.add(dataSetKey);
            events.add("countActiveAreas(" + dataSetKey.sourceId() + ")");
            failIfSet(countActiveAreasFailure);
            return activeAreaCount;
        }

        @Override
        public long beginVersion(DataVersionMetadata metadata) {
            record("beginVersion(" + metadata.source().sourceId() + ")");
            beganMetadata = metadata;
            failIfSet(beginVersionFailure);
            return VERSION_ID;
        }

        @Override
        public void storeAreas(long versionId, List<ImportedArea> areas) {
            record("storeAreas(" + versionId + ")");
            failIfSet(storeAreasFailure);
            storedAreas = List.copyOf(areas);
        }

        @Override
        public void activate(long versionId) {
            record("activate(" + versionId + ")");
            failIfSet(activateFailure);
        }

        @Override
        public void markFailed(long versionId) {
            record("markFailed(" + versionId + ")");
            failIfSet(markFailedFailure);
        }

        @Override
        public int deleteOldVersions(DataSetKey dataSetKey) {
            record("deleteOldVersions(" + dataSetKey.sourceId() + ")");
            failIfSet(deleteOldVersionsFailure);
            return deletedVersionCount;
        }

        private void record(String call) {
            calls.add(call);
            events.add(call);
        }

        private static void failIfSet(RuntimeException failure) {
            if (failure != null) {
                throw failure;
            }
        }
    }

    /** The given number of areas with distinct area keys. */
    private static List<ImportedArea> areas(int count) {
        return IntStream.range(0, count)
                .mapToObj(index -> fiveYearArea(String.format("01009800210%05d", index)))
                .toList();
    }

    private static ImportedArea fiveYearArea(String areaKey) {
        List<SupplyStatement> outlook = List.of(
                baseYear(2025, HeatSupplyCategory.HEAT_NETWORK_EXISTING),
                new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        Year.of(2030),
                        HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                        Optional.of(HeatSupplyQualifier.SUITABILITY_GIVEN),
                        Optional.empty(),
                        Optional.empty()),
                new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        Year.of(2035),
                        HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                        Optional.empty(),
                        Optional.of(new ExpectedPeriod(Optional.of(Year.of(2030)), Optional.of(Year.of(2035)))),
                        Optional.empty()),
                baseYear(2040, HeatSupplyCategory.DECENTRALISED),
                new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        Year.of(2045),
                        HeatSupplyCategory.HEAT_NETWORK_EXISTING,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.of(NetworkKind.NEW_HEAT_NETWORK)));
        return new ImportedArea(
                new HeatSupplyArea(City.BERLIN, new SourceReference(SOURCE_ID, areaKey), outlook),
                new AreaGeometry(new byte[] {1, 2, 3}, 25833));
    }

    private static SupplyStatement baseYear(int year, HeatSupplyCategory category) {
        return new SupplyStatement(
                StatementKind.BASE_YEAR, Year.of(year), category, Optional.empty(), Optional.empty(), Optional.empty());
    }
}
