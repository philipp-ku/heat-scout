package de.myheatplan.usecases.importing;

import static de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind.HEAT_PUMP_AIR_SOURCE;
import static de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.entry;

import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Summary of a building check import: areas and missing values per kind, anomalies and cleanup (#102). */
class BuildingCheckImportSummaryTest {

    private static final long VERSION_ID = 7L;
    private static final String CLEANUP_FAILURE = "connection lost";
    private static final AnomalyStatistics NO_ANOMALIES = new AnomalyStatistics(List.of(), List.of(), Map.of());
    private static final List<SourceAnomaly> ANOMALIES = List.of(
            new SourceAnomaly("1001", "potenzial_erdwaermepumpen", "abc"),
            new SourceAnomaly("1001", SourceAnomaly.GEOMETRY_FIELD, "Self-intersection"));

    /** Two areas per kind; one ground source value is missing, no air source value. */
    private static final Map<BuildingCheckKind, Integer> AREA_COUNTS = airSourceFirst(2, 2);

    private static final Map<BuildingCheckKind, Integer> MISSING_VALUE_COUNTS = airSourceFirst(0, 1);

    // --- of; the counting itself is tested in ImportBuildingCheckTest ---

    @Test
    void given_counts_of_both_kinds_when_summarised_then_they_are_kept_in_enum_order() {
        BuildingCheckImportSummary summary =
                BuildingCheckImportSummary.of(outcome(0), airSourceFirst(1, 2), airSourceFirst(0, 1), List.of());

        assertThat(summary.areaCounts())
                .containsExactly(entry(HEAT_PUMP_GROUND_SOURCE, 2), entry(HEAT_PUMP_AIR_SOURCE, 1));
        assertThat(summary.missingValueCounts())
                .containsExactly(entry(HEAT_PUMP_GROUND_SOURCE, 1), entry(HEAT_PUMP_AIR_SOURCE, 0));
    }

    @Test
    void given_anomalies_when_summarised_then_the_summary_carries_their_statistics() {
        BuildingCheckImportSummary summary =
                BuildingCheckImportSummary.of(outcome(0), AREA_COUNTS, MISSING_VALUE_COUNTS, ANOMALIES);

        assertThat(summary.anomalies()).isEqualTo(AnomalyStatistics.of(ANOMALIES));
        assertThat(summary.anomalies().unknownSourceValues()).containsExactly("abc");
        assertThat(summary.anomalies().geometryProblems()).containsExactly("Self-intersection");
    }

    @Test
    void given_version_deleted_count_and_cleanup_failure_when_summarised_then_all_are_kept() {
        DataVersionOutcome outcome = new DataVersionOutcome(VERSION_ID, 4, 3, Optional.of(CLEANUP_FAILURE));

        BuildingCheckImportSummary summary =
                BuildingCheckImportSummary.of(outcome, AREA_COUNTS, MISSING_VALUE_COUNTS, ANOMALIES);

        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
        assertThat(summary.deletedVersionCount()).isEqualTo(3);
        assertThat(summary.cleanupFailure()).contains(CLEANUP_FAILURE);
    }

    // --- compact constructor ---

    @Test
    void given_a_negative_deleted_version_count_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new BuildingCheckImportSummary(
                        VERSION_ID, Map.of(), Map.of(), NO_ANOMALIES, -1, Optional.empty()));
    }

    @Test
    void given_null_area_counts_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() ->
                        new BuildingCheckImportSummary(VERSION_ID, null, Map.of(), NO_ANOMALIES, 0, Optional.empty()));
    }

    @Test
    void given_null_missing_value_counts_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() ->
                        new BuildingCheckImportSummary(VERSION_ID, Map.of(), null, NO_ANOMALIES, 0, Optional.empty()));
    }

    @Test
    void given_null_anomalies_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() ->
                        new BuildingCheckImportSummary(VERSION_ID, Map.of(), Map.of(), null, 0, Optional.empty()));
    }

    @Test
    void given_a_null_cleanup_failure_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(
                        () -> new BuildingCheckImportSummary(VERSION_ID, Map.of(), Map.of(), NO_ANOMALIES, 0, null));
    }

    @Test
    void given_counts_in_any_order_when_created_then_they_are_iterated_in_enum_order() {
        BuildingCheckImportSummary summary = summaryWith(airSourceFirst(2, 3), airSourceFirst(0, 1));

        assertThat(summary.areaCounts())
                .containsExactly(entry(HEAT_PUMP_GROUND_SOURCE, 3), entry(HEAT_PUMP_AIR_SOURCE, 2));
        assertThat(summary.missingValueCounts())
                .containsExactly(entry(HEAT_PUMP_GROUND_SOURCE, 1), entry(HEAT_PUMP_AIR_SOURCE, 0));
    }

    @Test
    void given_the_input_maps_are_changed_after_creation_when_reading_then_the_changes_are_not_visible() {
        Map<BuildingCheckKind, Integer> areaCounts = airSourceFirst(2, 3);
        Map<BuildingCheckKind, Integer> missingValueCounts = airSourceFirst(0, 1);
        BuildingCheckImportSummary summary = summaryWith(areaCounts, missingValueCounts);

        areaCounts.clear();
        missingValueCounts.put(HEAT_PUMP_AIR_SOURCE, 99);

        assertThat(summary.areaCounts()).hasSize(2);
        assertThat(summary.missingValueCounts()).containsEntry(HEAT_PUMP_AIR_SOURCE, 0);
    }

    @Test
    void given_a_summary_when_modifying_its_maps_then_it_fails() {
        BuildingCheckImportSummary summary = summaryWith(airSourceFirst(2, 3), airSourceFirst(0, 1));

        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> summary.areaCounts().put(HEAT_PUMP_AIR_SOURCE, 99));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> summary.missingValueCounts().put(HEAT_PUMP_AIR_SOURCE, 99));
    }

    // --- toLogText ---

    @Test
    void given_a_filled_summary_when_rendered_as_log_text_then_it_is_one_line_with_all_counts_and_anomalies() {
        ImportReport report = BuildingCheckImportSummary.of(outcome(1), AREA_COUNTS, MISSING_VALUE_COUNTS, ANOMALIES);

        assertThat(report.toLogText())
                .isEqualTo("Imported data version 7: areas {HEAT_PUMP_GROUND_SOURCE=2, HEAT_PUMP_AIR_SOURCE=2}, "
                        + "missing values {HEAT_PUMP_GROUND_SOURCE=1, HEAT_PUMP_AIR_SOURCE=0}, "
                        + "unknown source values [abc], geometry problems [Self-intersection], "
                        + "anomalies {geometry=1, potenzial_erdwaermepumpen=1}, deleted 1 old data versions");
    }

    @Test
    void given_a_cleanup_failure_when_rendered_as_log_text_then_the_failure_message_follows_the_deleted_count() {
        BuildingCheckImportSummary summary = new BuildingCheckImportSummary(
                VERSION_ID, Map.of(), Map.of(), NO_ANOMALIES, 0, Optional.of(CLEANUP_FAILURE));

        assertThat(summary.toLogText())
                .isEqualTo("Imported data version 7: areas {}, missing values {}, unknown source values [], "
                        + "geometry problems [], anomalies {}, deleted 0 old data versions, "
                        + "cleanup of old data versions failed: connection lost");
    }

    // --- test data ---

    private static BuildingCheckImportSummary summaryWith(
            Map<BuildingCheckKind, Integer> areaCounts, Map<BuildingCheckKind, Integer> missingValueCounts) {
        return new BuildingCheckImportSummary(
                VERSION_ID, areaCounts, missingValueCounts, NO_ANOMALIES, 0, Optional.empty());
    }

    /** A mutable map whose insertion order is not the enum order. */
    private static Map<BuildingCheckKind, Integer> airSourceFirst(int airSource, int groundSource) {
        Map<BuildingCheckKind, Integer> counts = new LinkedHashMap<>();
        counts.put(HEAT_PUMP_AIR_SOURCE, airSource);
        counts.put(HEAT_PUMP_GROUND_SOURCE, groundSource);
        return counts;
    }

    private static DataVersionOutcome outcome(int deletedVersionCount) {
        return new DataVersionOutcome(VERSION_ID, 4, deletedVersionCount, Optional.empty());
    }
}
