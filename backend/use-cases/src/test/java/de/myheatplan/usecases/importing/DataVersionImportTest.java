package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * Unit test of the data version flow shared by all imports (#69 decision 2, ADR-0008, #25, #51, #57, #58, #59):
 * lock the source, prepare the content, count the active records, begin a version, store the content, reject an
 * empty or implausibly small run, activate, delete old versions, unlock. Failures keep the previously active
 * version; a failing cleanup does not fail the run. The tests use hand-written fakes for the store and the
 * content.
 */
class DataVersionImportTest {

    private static final String SOURCE_ID = "DS-BER-02";
    private static final DataSetKey DATA_SET_KEY = new DataSetKey(SOURCE_ID, DataSet.ADDRESSES);
    private static final long VERSION_ID = 42L;
    private static final String RECORD_NAME = "records";
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.ADDRESSES,
            new License(
                    "dl-de/zero-2-0",
                    "Datenlizenz Deutschland – Zero – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/zero-2-0")),
            Optional.empty());
    /** 2026-12-20 11:00 in Berlin. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-20T10:00:00Z"), BERLIN);
    /** The default threshold of 20 %: a run must store at least 80 % of the records of the active version. */
    private static final MaxAreaDrop MAX_DROP = new MaxAreaDrop(MaxAreaDrop.DEFAULT_PERCENT);

    private final RecordingStore store = new RecordingStore();
    private final RecordingContent content = new RecordingContent(store.events);
    private final DataVersionImport flow = new DataVersionImport(store, DESCRIPTION, CLOCK, MAX_DROP, RECORD_NAME);

    // --- success: order of the steps ---

    @Test
    void given_a_free_lock_when_run_then_all_steps_run_in_order_and_the_lock_is_released_last() {
        content.storedCount = 3;

        flow.run(content);

        assertThat(store.events)
                .containsExactly(
                        "tryLock(" + SOURCE_ID + ")",
                        "prepare",
                        "countActiveRecords",
                        "beginVersion(" + SOURCE_ID + ")",
                        "store(" + VERSION_ID + ")",
                        "activate(" + VERSION_ID + ")",
                        "deleteOldVersions(" + SOURCE_ID + ")",
                        "unlock(" + SOURCE_ID + ")");
    }

    @Test
    void given_a_successful_run_when_it_ends_then_the_outcome_carries_version_record_count_and_cleanup_result() {
        content.storedCount = 3;
        store.deletedVersionCount = 4;

        DataVersionOutcome outcome = flow.run(content);

        assertThat(outcome.versionId()).isEqualTo(VERSION_ID);
        assertThat(outcome.recordCount()).isEqualTo(3);
        assertThat(outcome.deletedVersionCount()).isEqualTo(4);
        assertThat(outcome.cleanupFailure()).isEmpty();
    }

    @Test
    void given_a_clock_when_run_then_the_version_is_begun_with_the_description_and_the_clock_date_as_import_date() {
        content.storedCount = 1;

        flow.run(content);

        assertThat(store.beganMetadata).isNotNull();
        assertThat(store.beganMetadata.source()).isEqualTo(DESCRIPTION);
        assertThat(store.beganMetadata.dataDate())
                .isEqualTo(new DataDate(LocalDate.of(2026, 12, 20), DataDateKind.IMPORT_DATE));
    }

    // --- lock ---

    @Test
    void given_another_import_holds_the_lock_when_run_then_it_fails_without_touching_the_content_or_writing() {
        store.lockBusy = true;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .withMessageContaining(DATA_SET_KEY.toString())
                .withMessageContaining("another import")
                .withNoCause();
        assertThat(store.events).containsExactly("tryLock(" + SOURCE_ID + ")");
    }

    // --- data set of the source (#119 criteria 3 and 4) ---

    @Test
    void given_a_description_with_a_data_set_when_run_then_exactly_this_data_set_is_locked_and_cleaned_up() {
        flow.run(content);

        assertThat(store.lockedKeys).as("locked data sets").containsExactly(DATA_SET_KEY);
        assertThat(store.cleanedUpKeys).as("cleaned up data sets").containsExactly(DATA_SET_KEY);
    }

    @Test
    void given_another_import_of_the_data_set_is_running_when_run_then_the_message_names_source_and_data_set() {
        store.lockBusy = true;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .withMessageContaining("DS-BER-02 (ADDRESSES)")
                .withMessageContaining("another import");
    }

    @Test
    void given_acquiring_the_lock_throws_when_run_then_it_fails_with_that_cause_without_touching_the_content() {
        IllegalStateException failure = new IllegalStateException("database unreachable");
        store.tryLockFailure = failure;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .withMessageContaining(DATA_SET_KEY.toString())
                .withCause(failure);
        assertThat(store.events).containsExactly("tryLock(" + SOURCE_ID + ")");
    }

    // --- prepare ---

    @Test
    void
            given_prepare_throws_an_import_failure_when_run_then_that_failure_is_thrown_unchanged_and_nothing_is_written() {
        ImportFailedException failure = new ImportFailedException("Source " + SOURCE_ID + " returned no records");
        content.prepareFailure = failure;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .isSameAs(failure);
        assertThat(store.calls).isEmpty();
        assertLockedAndReleasedOnce();
    }

    @Test
    void given_prepare_throws_another_failure_when_run_then_the_import_fails_with_that_cause_and_nothing_is_written() {
        IllegalStateException failure = new IllegalStateException("WFS answered HTTP 500");
        content.prepareFailure = failure;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .withMessageContaining(DATA_SET_KEY.toString())
                .withCause(failure);
        assertThat(store.calls).isEmpty();
        assertLockedAndReleasedOnce();
    }

    // --- counting the active records ---

    @Test
    void
            given_counting_the_active_records_fails_when_run_then_the_import_fails_with_that_cause_and_nothing_is_written() {
        IllegalStateException failure = new IllegalStateException("database down");
        content.countFailure = failure;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .withMessageContaining(DATA_SET_KEY.toString())
                .withCause(failure);
        assertThat(store.calls).isEmpty();
        assertLockedAndReleasedOnce();
    }

    // --- begin version ---

    @Test
    void given_begin_version_fails_when_run_then_the_import_fails_with_that_cause_and_nothing_else_is_written() {
        IllegalStateException failure = new IllegalStateException("database down");
        store.beginVersionFailure = failure;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .withCause(failure);
        assertThat(store.calls).containsExactly("beginVersion(" + SOURCE_ID + ")");
        assertThat(store.events).doesNotContain("store(" + VERSION_ID + ")");
        assertLockedAndReleasedOnce();
    }

    // --- store ---

    @Test
    void given_storing_fails_when_run_then_the_version_is_marked_failed_before_unlocking_and_not_activated() {
        IllegalStateException failure = new IllegalStateException("unique constraint violated");
        content.storeFailure = failure;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .withMessageContaining(DATA_SET_KEY.toString())
                .withCause(failure);
        assertThat(store.calls).containsExactly("beginVersion(" + SOURCE_ID + ")", "markFailed(" + VERSION_ID + ")");
        assertThat(store.events).endsWith("markFailed(" + VERSION_ID + ")", "unlock(" + SOURCE_ID + ")");
        assertNoOldVersionsDeleted();
    }

    @Test
    void
            given_storing_throws_an_import_failure_when_run_then_the_version_is_marked_failed_and_it_is_thrown_unchanged() {
        ImportFailedException failure = new ImportFailedException("Reading source " + SOURCE_ID + " failed");
        content.storeFailure = failure;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .isSameAs(failure);
        assertThat(store.calls).containsExactly("beginVersion(" + SOURCE_ID + ")", "markFailed(" + VERSION_ID + ")");
        assertLockedAndReleasedOnce();
    }

    @Test
    void given_storing_and_marking_failed_both_fail_when_run_then_the_mark_failure_is_suppressed_on_the_cause() {
        IllegalStateException failure = new IllegalStateException("unique constraint violated");
        IllegalStateException markFailedFailure = new IllegalStateException("connection lost");
        content.storeFailure = failure;
        store.markFailedFailure = markFailedFailure;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .withCause(failure)
                .satisfies(
                        thrown -> assertThat(thrown.getCause().getSuppressed()).containsExactly(markFailedFailure));
        assertThat(store.calls).doesNotContain("activate(" + VERSION_ID + ")");
        assertLockedAndReleasedOnce();
    }

    // --- empty run ---

    @Test
    void given_the_content_stores_no_records_when_run_then_the_version_is_marked_failed_and_not_activated() {
        content.storedCount = 0;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .withMessageContaining(DATA_SET_KEY.toString())
                .withMessageContaining("no " + RECORD_NAME)
                .withNoCause();
        assertThat(store.calls).containsExactly("beginVersion(" + SOURCE_ID + ")", "markFailed(" + VERSION_ID + ")");
        assertNoOldVersionsDeleted();
        assertLockedAndReleasedOnce();
    }

    // --- drop check (#59) ---

    @Test
    void given_fewer_than_80_percent_of_the_active_records_when_run_then_the_version_is_marked_failed_not_activated() {
        content.activeCount = OptionalInt.of(10);
        content.storedCount = 7;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .withMessageContaining(DATA_SET_KEY.toString())
                .withMessageContaining("7 " + RECORD_NAME)
                .withMessageContaining("10 " + RECORD_NAME)
                .withMessageContaining("80 %");
        assertThat(store.events)
                .containsSubsequence(
                        "store(" + VERSION_ID + ")", "markFailed(" + VERSION_ID + ")", "unlock(" + SOURCE_ID + ")");
        assertThat(store.calls).doesNotContain("activate(" + VERSION_ID + ")");
        assertNoOldVersionsDeleted();
    }

    @Test
    void
            given_an_implausible_drop_and_marking_failed_also_fails_when_run_then_that_failure_is_suppressed_on_the_thrown_one() {
        IllegalStateException markFailedFailure = new IllegalStateException("connection lost");
        content.activeCount = OptionalInt.of(10);
        content.storedCount = 7;
        store.markFailedFailure = markFailedFailure;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .satisfies(thrown -> assertThat(thrown.getSuppressed()).containsExactly(markFailedFailure));
        assertLockedAndReleasedOnce();
    }

    @Test
    void given_exactly_80_percent_of_the_active_records_when_run_then_the_version_is_activated() {
        content.activeCount = OptionalInt.of(10);
        content.storedCount = 8;

        DataVersionOutcome outcome = flow.run(content);

        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "activate(" + VERSION_ID + ")",
                        "deleteOldVersions(" + SOURCE_ID + ")");
        assertThat(outcome.recordCount()).isEqualTo(8);
    }

    @Test
    void given_no_active_version_when_run_with_a_single_record_then_the_version_is_activated() {
        content.activeCount = OptionalInt.empty();
        content.storedCount = 1;

        flow.run(content);

        assertThat(store.calls).contains("activate(" + VERSION_ID + ")");
    }

    // --- activate ---

    @Test
    void given_activating_fails_when_run_then_the_version_is_marked_failed_and_the_import_fails_with_that_cause() {
        IllegalStateException failure = new IllegalStateException("version is not importing");
        content.storedCount = 3;
        store.activateFailure = failure;

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(() -> flow.run(content))
                .withCause(failure);
        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "activate(" + VERSION_ID + ")",
                        "markFailed(" + VERSION_ID + ")");
        assertNoOldVersionsDeleted();
        assertLockedAndReleasedOnce();
    }

    // --- cleanup (#58) ---

    @Test
    void given_deleting_old_versions_fails_when_run_then_the_run_succeeds_and_the_outcome_reports_the_failure() {
        content.storedCount = 3;
        store.deleteOldVersionsFailure = new IllegalStateException("connection lost");

        DataVersionOutcome outcome = flow.run(content);

        assertThat(outcome.versionId()).isEqualTo(VERSION_ID);
        assertThat(outcome.deletedVersionCount()).isZero();
        assertThat(outcome.cleanupFailure())
                .hasValueSatisfying(failure -> assertThat(failure).contains("connection lost"));
        assertThat(store.calls).doesNotContain("markFailed(" + VERSION_ID + ")");
        assertLockedAndReleasedOnce();
    }

    // --- constructor ---

    @Test
    void given_a_null_store_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new DataVersionImport(null, DESCRIPTION, CLOCK, MAX_DROP, RECORD_NAME));
    }

    @Test
    void given_a_null_description_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new DataVersionImport(store, null, CLOCK, MAX_DROP, RECORD_NAME));
    }

    @Test
    void given_a_null_clock_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new DataVersionImport(store, DESCRIPTION, null, MAX_DROP, RECORD_NAME));
    }

    @Test
    void given_a_null_max_drop_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new DataVersionImport(store, DESCRIPTION, CLOCK, null, RECORD_NAME));
    }

    @Test
    void given_a_null_record_name_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new DataVersionImport(store, DESCRIPTION, CLOCK, MAX_DROP, null));
    }

    // --- fakes ---

    private void assertNoOldVersionsDeleted() {
        assertThat(store.events).noneMatch(event -> event.startsWith("deleteOldVersions("));
    }

    /** The lock of the source was taken first and released exactly once, as the last event. */
    private void assertLockedAndReleasedOnce() {
        assertThat(store.events).startsWith("tryLock(" + SOURCE_ID + ")");
        assertThat(store.events).endsWith("unlock(" + SOURCE_ID + ")");
        assertThat(store.events)
                .filteredOn(event -> event.startsWith("unlock("))
                .hasSize(1);
    }

    /**
     * Records every step in the shared event list; each step can be made to fail. Stores one record and has no
     * active version unless configured otherwise.
     */
    private static final class RecordingContent implements DataVersionContent {

        private final List<String> events;
        private RuntimeException prepareFailure;
        private RuntimeException countFailure;
        private RuntimeException storeFailure;
        private OptionalInt activeCount = OptionalInt.empty();
        private int storedCount = 1;

        private RecordingContent(List<String> events) {
            this.events = events;
        }

        @Override
        public void prepare() {
            events.add("prepare");
            failIfSet(prepareFailure);
        }

        @Override
        public OptionalInt countActiveRecords() {
            events.add("countActiveRecords");
            failIfSet(countFailure);
            return activeCount;
        }

        @Override
        public int store(long versionId) {
            events.add("store(" + versionId + ")");
            failIfSet(storeFailure);
            return storedCount;
        }
    }

    /**
     * Records every call in order; each method can be made to fail. {@code calls} holds the data version calls,
     * {@code events} additionally the lock calls and the steps of the content.
     */
    private static final class RecordingStore implements DataVersionStore {

        private final List<String> calls = new ArrayList<>();
        private final List<String> events = new ArrayList<>();
        private final List<DataSetKey> lockedKeys = new ArrayList<>();
        private final List<DataSetKey> cleanedUpKeys = new ArrayList<>();
        private boolean lockBusy;
        private RuntimeException tryLockFailure;
        private DataVersionMetadata beganMetadata;
        private RuntimeException beginVersionFailure;
        private RuntimeException activateFailure;
        private RuntimeException markFailedFailure;
        private int deletedVersionCount;
        private RuntimeException deleteOldVersionsFailure;

        @Override
        public Optional<SourceLock> tryLock(DataSetKey dataSetKey) {
            String sourceId = dataSetKey.sourceId();
            lockedKeys.add(dataSetKey);
            events.add("tryLock(" + sourceId + ")");
            failIfSet(tryLockFailure);
            if (lockBusy) {
                return Optional.empty();
            }
            return Optional.of(() -> events.add("unlock(" + sourceId + ")"));
        }

        @Override
        public long beginVersion(DataVersionMetadata metadata) {
            record("beginVersion(" + metadata.source().sourceId() + ")");
            beganMetadata = metadata;
            failIfSet(beginVersionFailure);
            return VERSION_ID;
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
            cleanedUpKeys.add(dataSetKey);
            record("deleteOldVersions(" + dataSetKey.sourceId() + ")");
            failIfSet(deleteOldVersionsFailure);
            return deletedVersionCount;
        }

        private void record(String call) {
            calls.add(call);
            events.add(call);
        }
    }

    private static void failIfSet(RuntimeException failure) {
        if (failure != null) {
            throw failure;
        }
    }
}
