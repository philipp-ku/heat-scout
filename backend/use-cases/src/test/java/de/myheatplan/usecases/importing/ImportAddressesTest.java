package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.entry;

import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Unit test of the address import use case with hand-written fakes (#69, US-201, ADR-0008): the source hands the
 * addresses over page by page into one new data version, which is activated only after all pages are stored and
 * the run passed the empty and drop checks; old versions are deleted afterwards. No message contains a single
 * address (NFR-001, #69 criterion 5).
 */
class ImportAddressesTest {

    private static final String SOURCE_ID = "DS-BER-02";
    private static final DataSetKey DATA_SET_KEY = new DataSetKey(SOURCE_ID, DataSet.ADDRESSES);
    private static final long VERSION_ID = 42L;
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
    /** The default threshold of 20 %: a run must read at least 80 % of the addresses of the active version. */
    private static final MaxAreaDrop MAX_DROP = new MaxAreaDrop(MaxAreaDrop.DEFAULT_PERCENT);

    /**
     * Street, house numbers and postcode of the test addresses; distinctive, so a message that contains an address
     * is recognised.
     */
    private static final String STREET = "Prüfgasse";

    private static final String POSTCODE = "10999";
    private static final List<String> ADDRESS_TEXTS = List.of(STREET, "9871", "9872", "9873", POSTCODE);

    private static final List<ImportedAddress> FIRST_PAGE = List.of(address(9871), address(9872));
    private static final List<ImportedAddress> SECOND_PAGE = List.of(address(9873));
    private static final List<SourceAnomaly> ANOMALIES =
            List.of(new SourceAnomaly("0000009999", "strnam", SourceAnomaly.MISSING));

    private final RecordingStore store = new RecordingStore();

    // --- #69 criterion 1 and 3: all pages go into one version, which is activated after success ---

    @Test
    void given_two_pages_when_run_then_both_are_stored_into_one_version_which_is_then_activated_and_cleaned_up() {
        useCase(recordingSourceServing(List.of(FIRST_PAGE, SECOND_PAGE), ANOMALIES))
                .run();

        assertThat(store.events)
                .containsExactly(
                        "tryLock(" + SOURCE_ID + ")",
                        "countActiveAddresses(" + SOURCE_ID + ")",
                        "beginVersion(" + SOURCE_ID + ")",
                        "read",
                        "storeAddresses(" + VERSION_ID + ", 2)",
                        "storeAddresses(" + VERSION_ID + ", 1)",
                        "activate(" + VERSION_ID + ")",
                        "deleteOldVersions(" + SOURCE_ID + ")",
                        "unlock(" + SOURCE_ID + ")");
        assertThat(store.storedAddresses).containsExactly(address(9871), address(9872), address(9873));
    }

    @Test
    void given_two_pages_and_one_anomaly_when_run_then_the_summary_counts_addresses_anomalies_and_deleted_versions() {
        store.deletedVersionCount = 2;

        AddressImportSummary summary = useCase(sourceServing(List.of(FIRST_PAGE, SECOND_PAGE), ANOMALIES))
                .run();

        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
        assertThat(summary.addressCount()).isEqualTo(3);
        assertThat(summary.anomalyCountsByField()).containsExactly(entry("strnam", 1L));
        assertThat(summary.deletedVersionCount()).isEqualTo(2);
        assertThat(summary.cleanupFailure()).isEmpty();
    }

    @Test
    void given_a_run_when_the_version_is_begun_then_it_carries_the_description_and_the_clock_date_as_import_date() {
        useCase(sourceServing(List.of(FIRST_PAGE), List.of())).run();

        assertThat(store.beganMetadata).isNotNull();
        assertThat(store.beganMetadata.source()).isEqualTo(DESCRIPTION);
        assertThat(store.beganMetadata.dataDate())
                .isEqualTo(new DataDate(LocalDate.of(2026, 12, 20), DataDateKind.IMPORT_DATE));
    }

    @Test
    void given_the_use_case_then_it_is_an_import_run() {
        assertThat(useCase(sourceServing(List.of(FIRST_PAGE), List.of()))).isInstanceOf(ImportRun.class);
    }

    // --- #119 criterion 5: the drop check compares with the active version of the same data set ---

    @Test
    void given_a_description_with_a_data_set_when_run_then_the_active_addresses_of_this_data_set_are_counted() {
        useCase(sourceServing(List.of(FIRST_PAGE), List.of())).run();

        assertThat(store.countedKeys).containsExactly(DATA_SET_KEY);
    }

    // --- lock ---

    @Test
    void given_another_import_of_the_source_holds_the_lock_when_run_then_it_fails_without_reading_or_writing() {
        store.lockBusy = true;
        ImportAddresses useCase = useCase(recordingSourceServing(List.of(FIRST_PAGE), List.of()));

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(DATA_SET_KEY.toString())
                .withMessageContaining("another import");
        assertThat(store.events).containsExactly("tryLock(" + SOURCE_ID + ")");
    }

    // --- #69 criterion 3: a failing run keeps the active version ---

    @Test
    void given_the_source_fails_after_the_first_page_when_run_then_the_version_is_marked_failed_and_not_activated() {
        IllegalStateException failure = new IllegalStateException("WFS answered HTTP 500");
        ImportAddresses useCase = useCase(sourceFailingAfter(FIRST_PAGE, failure));

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(DATA_SET_KEY.toString())
                .havingRootCause()
                .isSameAs(failure);
        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAddresses(" + VERSION_ID + ", 2)",
                        "markFailed(" + VERSION_ID + ")");
        assertNoOldVersionsDeleted();
        assertLockedAndReleasedOnce();
    }

    @Test
    void given_storing_a_page_fails_when_run_then_the_version_is_marked_failed_and_not_activated() {
        IllegalStateException failure = new IllegalStateException("unique constraint violated");
        store.storeAddressesFailure = failure;
        ImportAddresses useCase = useCase(sourceServing(List.of(FIRST_PAGE, SECOND_PAGE), List.of()));

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(DATA_SET_KEY.toString())
                .havingRootCause()
                .isSameAs(failure);
        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAddresses(" + VERSION_ID + ", 2)",
                        "markFailed(" + VERSION_ID + ")");
        assertNoOldVersionsDeleted();
        assertLockedAndReleasedOnce();
    }

    @Test
    void given_the_source_returns_no_addresses_when_run_then_the_version_is_marked_failed_and_not_activated() {
        ImportAddresses useCase = useCase(sourceServing(List.of(), List.of()));

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(DATA_SET_KEY.toString())
                .withMessageContaining("no addresses");
        assertThat(store.calls).containsExactly("beginVersion(" + SOURCE_ID + ")", "markFailed(" + VERSION_ID + ")");
        assertNoOldVersionsDeleted();
        assertLockedAndReleasedOnce();
    }

    // --- #69 criterion 3: the drop check of the heat supply import (#59) applies to addresses ---

    @Test
    void given_fewer_than_80_percent_of_the_active_addresses_when_run_then_they_are_stored_but_not_activated() {
        store.activeAddressCount = OptionalInt.of(4);
        ImportAddresses useCase = useCase(sourceServing(List.of(FIRST_PAGE, SECOND_PAGE), List.of()));

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(DATA_SET_KEY.toString())
                .withMessageContaining("3 addresses")
                .withMessageContaining("4 addresses")
                .withMessageContaining("80 %");
        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAddresses(" + VERSION_ID + ", 2)",
                        "storeAddresses(" + VERSION_ID + ", 1)",
                        "markFailed(" + VERSION_ID + ")");
        assertNoOldVersionsDeleted();
    }

    @Test
    void given_exactly_80_percent_of_the_active_addresses_when_run_then_the_version_is_activated() {
        store.activeAddressCount = OptionalInt.of(5);
        List<ImportedAddress> fourAddresses = IntStream.rangeClosed(1, 4)
                .mapToObj(ImportAddressesTest::address)
                .toList();

        AddressImportSummary summary =
                useCase(sourceServing(List.of(fourAddresses), List.of())).run();

        assertThat(store.calls).contains("activate(" + VERSION_ID + ")");
        assertThat(summary.addressCount()).isEqualTo(4);
    }

    @Test
    void given_no_active_version_when_run_with_a_single_address_then_the_version_is_activated() {
        store.activeAddressCount = OptionalInt.empty();

        useCase(sourceServing(List.of(SECOND_PAGE), List.of())).run();

        assertThat(store.calls).contains("activate(" + VERSION_ID + ")");
    }

    // --- #69 criterion 5: no single address in any failure message ---

    @Test
    void given_any_failure_when_run_then_its_message_contains_no_street_house_number_or_postcode() {
        List<String> messages = new ArrayList<>();
        messages.add(failureMessageOf(() -> {
            RecordingStore busy = new RecordingStore();
            busy.lockBusy = true;
            return new ImportAddresses(
                    sourceServing(List.of(FIRST_PAGE), List.of()), busy, DESCRIPTION, CLOCK, MAX_DROP);
        }));
        messages.add(failureMessageOf(() -> useCase(sourceFailingAfter(FIRST_PAGE, new IllegalStateException("x")))));
        messages.add(failureMessageOf(() -> useCase(sourceServing(List.of(), List.of()))));
        messages.add(failureMessageOf(() -> {
            RecordingStore dropping = new RecordingStore();
            dropping.activeAddressCount = OptionalInt.of(100);
            return new ImportAddresses(
                    sourceServing(List.of(FIRST_PAGE), ANOMALIES), dropping, DESCRIPTION, CLOCK, MAX_DROP);
        }));
        messages.add(failureMessageOf(() -> {
            RecordingStore failing = new RecordingStore();
            failing.storeAddressesFailure = new IllegalStateException("insert failed");
            return new ImportAddresses(
                    sourceServing(List.of(FIRST_PAGE), List.of()), failing, DESCRIPTION, CLOCK, MAX_DROP);
        }));

        assertThat(messages)
                .hasSize(5)
                .allSatisfy(message ->
                        assertThat(message).isNotBlank().doesNotContain(ADDRESS_TEXTS.toArray(String[]::new)));
    }

    @Test
    void given_a_successful_run_with_anomalies_when_logged_then_the_log_text_contains_no_address() {
        AddressImportSummary summary = useCase(sourceServing(List.of(FIRST_PAGE, SECOND_PAGE), ANOMALIES))
                .run();

        assertThat(summary.toLogText()).doesNotContain(ADDRESS_TEXTS.toArray(String[]::new));
    }

    // --- constructor ---

    @Test
    void given_a_null_source_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportAddresses(null, store, DESCRIPTION, CLOCK, MAX_DROP));
    }

    @Test
    void given_a_null_store_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportAddresses(
                        sourceServing(List.of(FIRST_PAGE), List.of()), null, DESCRIPTION, CLOCK, MAX_DROP));
    }

    @Test
    void given_a_null_description_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportAddresses(
                        sourceServing(List.of(FIRST_PAGE), List.of()), store, null, CLOCK, MAX_DROP));
    }

    @Test
    void given_a_null_clock_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportAddresses(
                        sourceServing(List.of(FIRST_PAGE), List.of()), store, DESCRIPTION, null, MAX_DROP));
    }

    @Test
    void given_a_null_max_drop_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportAddresses(
                        sourceServing(List.of(FIRST_PAGE), List.of()), store, DESCRIPTION, CLOCK, null));
    }

    // --- fakes and test data ---

    private ImportAddresses useCase(AddressSource source) {
        return new ImportAddresses(source, store, DESCRIPTION, CLOCK, MAX_DROP);
    }

    private static String failureMessageOf(Supplier<ImportAddresses> useCase) {
        ImportAddresses created = useCase.get();
        try {
            created.run();
        } catch (ImportFailedException e) {
            return e.getMessage();
        }
        throw new AssertionError("expected the run to fail");
    }

    /** A source that hands over the given pages in order and returns the given anomalies. */
    private static AddressSource sourceServing(List<List<ImportedAddress>> pages, List<SourceAnomaly> anomalies) {
        return consumer -> {
            pages.forEach(consumer);
            return anomalies;
        };
    }

    /** Like {@link #sourceServing}, and records its read in the event list of the store. */
    private AddressSource recordingSourceServing(List<List<ImportedAddress>> pages, List<SourceAnomaly> anomalies) {
        return consumer -> {
            store.events.add("read");
            pages.forEach(consumer);
            return anomalies;
        };
    }

    /** A source that hands over one page and then fails, as a WFS that breaks off during paging. */
    private static AddressSource sourceFailingAfter(List<ImportedAddress> page, RuntimeException failure) {
        return consumer -> {
            consumer.accept(page);
            throw failure;
        };
    }

    private void assertNoOldVersionsDeleted() {
        assertThat(store.events).noneMatch(event -> event.startsWith("deleteOldVersions("));
    }

    private void assertLockedAndReleasedOnce() {
        assertThat(store.events).startsWith("tryLock(" + SOURCE_ID + ")");
        assertThat(store.events).endsWith("unlock(" + SOURCE_ID + ")");
        assertThat(store.events)
                .filteredOn(event -> event.startsWith("unlock("))
                .hasSize(1);
    }

    private static ImportedAddress address(int houseNumber) {
        return new ImportedAddress(
                new Address(
                        City.BERLIN,
                        String.format("%010d", houseNumber),
                        STREET,
                        houseNumber,
                        Optional.empty(),
                        POSTCODE,
                        "Kreuzberg",
                        "Friedrichshain-Kreuzberg"),
                new AreaGeometry(new byte[] {1, 2, 3}, 25833));
    }

    /**
     * Records every call in order; each method can be made to fail. {@code calls} holds the data version and store
     * calls with the batch size, {@code events} additionally the lock calls, the counting of the active addresses and
     * reads of a recording source. Without an explicit count there is no active version.
     */
    private static final class RecordingStore implements AddressStore {

        private final List<String> calls = new ArrayList<>();
        private final List<String> events = new ArrayList<>();
        private final List<ImportedAddress> storedAddresses = new ArrayList<>();
        private final List<DataSetKey> countedKeys = new ArrayList<>();
        private boolean lockBusy;
        private DataVersionMetadata beganMetadata;
        private RuntimeException storeAddressesFailure;
        private int deletedVersionCount;
        private OptionalInt activeAddressCount = OptionalInt.empty();

        @Override
        public Optional<SourceLock> tryLock(DataSetKey dataSetKey) {
            String sourceId = dataSetKey.sourceId();
            events.add("tryLock(" + sourceId + ")");
            if (lockBusy) {
                return Optional.empty();
            }
            return Optional.of(() -> events.add("unlock(" + sourceId + ")"));
        }

        @Override
        public OptionalInt countActiveAddresses(DataSetKey dataSetKey) {
            countedKeys.add(dataSetKey);
            events.add("countActiveAddresses(" + dataSetKey.sourceId() + ")");
            return activeAddressCount;
        }

        @Override
        public long beginVersion(DataVersionMetadata metadata) {
            record("beginVersion(" + metadata.source().sourceId() + ")");
            beganMetadata = metadata;
            return VERSION_ID;
        }

        @Override
        public void storeAddresses(long versionId, List<ImportedAddress> batch) {
            record("storeAddresses(" + versionId + ", " + batch.size() + ")");
            if (storeAddressesFailure != null) {
                throw storeAddressesFailure;
            }
            storedAddresses.addAll(batch);
        }

        @Override
        public void activate(long versionId) {
            record("activate(" + versionId + ")");
        }

        @Override
        public void markFailed(long versionId) {
            record("markFailed(" + versionId + ")");
        }

        @Override
        public int deleteOldVersions(DataSetKey dataSetKey) {
            record("deleteOldVersions(" + dataSetKey.sourceId() + ")");
            return deletedVersionCount;
        }

        private void record(String call) {
            calls.add(call);
            events.add(call);
        }
    }
}
