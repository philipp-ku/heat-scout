package de.heatscout.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.domain.shared.heatsupply.ExpectedPeriod;
import de.heatscout.domain.shared.heatsupply.HeatSupplyArea;
import de.heatscout.domain.shared.heatsupply.HeatSupplyCategory;
import de.heatscout.domain.shared.heatsupply.HeatSupplyQualifier;
import de.heatscout.domain.shared.heatsupply.NetworkKind;
import de.heatscout.domain.shared.heatsupply.SourceReference;
import de.heatscout.domain.shared.heatsupply.StatementKind;
import de.heatscout.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Unit test of the import use case with hand-written fakes (#25, ADR-0008). */
class ImportHeatSupplyAreasTest {

    private static final String SOURCE_ID = "DS-BER-01";
    private static final long VERSION_ID = 42L;

    private static final SourceReadResult RESULT = new SourceReadResult(
            List.of(fiveYearArea("0100980021000400"), fiveYearArea("0100990071000000")),
            List.of(new SourceAnomaly("0100990071000000", "wvg_2035", "Neue Kategorie")));

    private final RecordingStore store = new RecordingStore();

    // --- #25 criterion 1 and 2: store as a new version and activate after success ---

    @Test
    void given_the_source_returns_areas_when_run_then_a_version_is_begun_stored_and_activated_in_this_order() {
        new ImportHeatSupplyAreas(sourceReturning(RESULT), store, SOURCE_ID).run();

        assertThat(store.calls)
                .containsExactly(
                        "beginVersion(" + SOURCE_ID + ")",
                        "storeAreas(" + VERSION_ID + ")",
                        "activate(" + VERSION_ID + ")");
        assertThat(store.storedAreas).isEqualTo(RESULT.areas());
    }

    @Test
    void given_the_source_returns_areas_when_run_then_the_summary_describes_the_stored_version() {
        ImportSummary summary = new ImportHeatSupplyAreas(sourceReturning(RESULT), store, SOURCE_ID).run();

        assertThat(summary).isEqualTo(ImportSummary.of(VERSION_ID, RESULT));
        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
        assertThat(summary.areaCount()).isEqualTo(2);
        assertThat(summary.statementCount()).isEqualTo(10);
    }

    // --- #25 criterion 3: failures keep the previous version active ---

    @Test
    void given_the_source_fails_when_run_then_the_import_fails_with_that_cause_and_nothing_is_written() {
        HeatSupplySourceException failure = new HeatSupplySourceException("WFS answered HTTP 500");
        ImportHeatSupplyAreas useCase = new ImportHeatSupplyAreas(sourceThrowing(failure), store, SOURCE_ID);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withCause(failure);
        assertThat(store.calls).isEmpty();
    }

    @Test
    void given_the_source_returns_no_areas_when_run_then_the_import_fails_and_nothing_is_written() {
        SourceReadResult empty = new SourceReadResult(List.of(), List.of());
        ImportHeatSupplyAreas useCase = new ImportHeatSupplyAreas(sourceReturning(empty), store, SOURCE_ID);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(SOURCE_ID)
                .withMessageContaining("no areas")
                .withNoCause();
        assertThat(store.calls).isEmpty();
    }

    @Test
    void given_begin_version_fails_when_run_then_the_import_fails_and_nothing_else_is_called() {
        IllegalStateException failure = new IllegalStateException("database down");
        store.beginVersionFailure = failure;
        ImportHeatSupplyAreas useCase = new ImportHeatSupplyAreas(sourceReturning(RESULT), store, SOURCE_ID);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withCause(failure);
        assertThat(store.calls).containsExactly("beginVersion(" + SOURCE_ID + ")");
    }

    @Test
    void given_storing_fails_when_run_then_the_version_is_marked_failed_not_activated_and_the_import_fails() {
        IllegalStateException failure = new IllegalStateException("unique constraint violated");
        store.storeAreasFailure = failure;
        ImportHeatSupplyAreas useCase = new ImportHeatSupplyAreas(sourceReturning(RESULT), store, SOURCE_ID);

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
        ImportHeatSupplyAreas useCase = new ImportHeatSupplyAreas(sourceReturning(RESULT), store, SOURCE_ID);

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
        ImportHeatSupplyAreas useCase = new ImportHeatSupplyAreas(sourceReturning(RESULT), store, SOURCE_ID);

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

        ImportSummary summary = new ImportHeatSupplyAreas(sourceReturning(result), store, SOURCE_ID).run();

        assertThat(summary.unknownSourceValues()).containsExactly("Alte Kategorie", "Neue Kategorie");
    }

    // --- constructor ---

    @Test
    void given_a_null_source_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new ImportHeatSupplyAreas(null, store, SOURCE_ID));
    }

    @Test
    void given_a_null_store_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportHeatSupplyAreas(sourceReturning(RESULT), null, SOURCE_ID));
    }

    @Test
    void given_a_null_source_id_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportHeatSupplyAreas(sourceReturning(RESULT), store, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_source_id_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ImportHeatSupplyAreas(sourceReturning(RESULT), store, blank));
    }

    // --- fakes and test data ---

    private static HeatSupplyAreaSource sourceReturning(SourceReadResult result) {
        return () -> result;
    }

    private static HeatSupplyAreaSource sourceThrowing(RuntimeException failure) {
        return () -> {
            throw failure;
        };
    }

    /** Records every call in order; each method can be made to fail. */
    private static final class RecordingStore implements HeatSupplyAreaStore {

        private final List<String> calls = new ArrayList<>();
        private List<ImportedArea> storedAreas = List.of();
        private RuntimeException beginVersionFailure;
        private RuntimeException storeAreasFailure;
        private RuntimeException activateFailure;
        private RuntimeException markFailedFailure;

        @Override
        public long beginVersion(String sourceId) {
            calls.add("beginVersion(" + sourceId + ")");
            failIfSet(beginVersionFailure);
            return VERSION_ID;
        }

        @Override
        public void storeAreas(long versionId, List<ImportedArea> areas) {
            calls.add("storeAreas(" + versionId + ")");
            failIfSet(storeAreasFailure);
            storedAreas = List.copyOf(areas);
        }

        @Override
        public void activate(long versionId) {
            calls.add("activate(" + versionId + ")");
            failIfSet(activateFailure);
        }

        @Override
        public void markFailed(long versionId) {
            calls.add("markFailed(" + versionId + ")");
            failIfSet(markFailedFailure);
        }

        private static void failIfSet(RuntimeException failure) {
            if (failure != null) {
                throw failure;
            }
        }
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
