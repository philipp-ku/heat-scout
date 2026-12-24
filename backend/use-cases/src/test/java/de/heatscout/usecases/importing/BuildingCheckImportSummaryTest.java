package de.heatscout.usecases.importing;

import static de.heatscout.domain.shared.buildingcheck.BuildingCheckKind.BUILDING_AGE;
import static de.heatscout.domain.shared.buildingcheck.BuildingCheckKind.BUILDING_TYPE;
import static de.heatscout.domain.shared.buildingcheck.BuildingCheckKind.HEAT_PUMP_AIR_SOURCE;
import static de.heatscout.domain.shared.buildingcheck.BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.entry;

import de.heatscout.domain.shared.buildingcheck.BuildingAge;
import de.heatscout.domain.shared.buildingcheck.BuildingAgeClass;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckArea;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckFact;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckKind;
import de.heatscout.domain.shared.buildingcheck.BuildingType;
import de.heatscout.domain.shared.buildingcheck.BuildingTypeCategory;
import de.heatscout.domain.shared.buildingcheck.HeatPumpPotential;
import de.heatscout.domain.shared.buildingcheck.HeatPumpType;
import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.domain.shared.heatsupply.SourceReference;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** Summary of a building check import: areas and missing values per kind, anomalies and cleanup (#102). */
class BuildingCheckImportSummaryTest {

    private static final long VERSION_ID = 7L;
    private static final String CLEANUP_FAILURE = "connection lost";
    private static final AnomalyStatistics NO_ANOMALIES = new AnomalyStatistics(List.of(), List.of(), Map.of());
    private static final List<SourceAnomaly> ANOMALIES = List.of(
            new SourceAnomaly("1001", "potenzial_erdwaermepumpen", "abc"),
            new SourceAnomaly("1001", SourceAnomaly.GEOMETRY_FIELD, "Self-intersection"));

    /** Two areas per kind; one ground source value is missing, one air source value is 0. */
    private static final BuildingCheckReadResult RESULT = new BuildingCheckReadResult(
            List.of(
                    area("1001", HeatPumpType.GROUND_SOURCE, OptionalInt.empty()),
                    area("1002", HeatPumpType.GROUND_SOURCE, OptionalInt.of(57)),
                    area("1001", HeatPumpType.AIR_SOURCE, OptionalInt.of(0)),
                    area("1002", HeatPumpType.AIR_SOURCE, OptionalInt.of(100))),
            ANOMALIES);

    // --- of ---

    @Test
    void given_areas_of_both_kinds_when_summarised_then_the_areas_are_counted_per_kind_in_enum_order() {
        BuildingCheckReadResult airSourceFirst = new BuildingCheckReadResult(
                List.of(
                        area("1001", HeatPumpType.AIR_SOURCE, OptionalInt.of(1)),
                        area("1001", HeatPumpType.GROUND_SOURCE, OptionalInt.of(2)),
                        area("1002", HeatPumpType.GROUND_SOURCE, OptionalInt.of(3))),
                List.of());

        BuildingCheckImportSummary summary =
                BuildingCheckImportSummary.of(VERSION_ID, airSourceFirst, 0, Optional.empty());

        assertThat(summary.areaCounts())
                .containsExactly(entry(HEAT_PUMP_GROUND_SOURCE, 2), entry(HEAT_PUMP_AIR_SOURCE, 1));
    }

    @Test
    void given_a_missing_and_a_zero_value_when_summarised_then_only_the_missing_one_is_counted_and_0_is_shown() {
        BuildingCheckImportSummary summary = BuildingCheckImportSummary.of(VERSION_ID, RESULT, 0, Optional.empty());

        assertThat(summary.missingValueCounts())
                .containsExactly(entry(HEAT_PUMP_GROUND_SOURCE, 1), entry(HEAT_PUMP_AIR_SOURCE, 0));
    }

    @Test
    void given_areas_of_one_kind_when_summarised_then_only_this_kind_is_contained() {
        BuildingCheckReadResult airSourceOnly = new BuildingCheckReadResult(
                List.of(area("1001", HeatPumpType.AIR_SOURCE, OptionalInt.empty())), List.of());

        BuildingCheckImportSummary summary =
                BuildingCheckImportSummary.of(VERSION_ID, airSourceOnly, 0, Optional.empty());

        assertThat(summary.areaCounts()).containsExactly(entry(HEAT_PUMP_AIR_SOURCE, 1));
        assertThat(summary.missingValueCounts()).containsExactly(entry(HEAT_PUMP_AIR_SOURCE, 1));
    }

    @Test
    void given_an_empty_result_when_summarised_then_the_counts_are_empty() {
        BuildingCheckImportSummary summary = BuildingCheckImportSummary.of(
                VERSION_ID, new BuildingCheckReadResult(List.of(), List.of()), 0, Optional.empty());

        assertThat(summary.areaCounts()).isEmpty();
        assertThat(summary.missingValueCounts()).isEmpty();
    }

    @Test
    void given_anomalies_when_summarised_then_the_summary_carries_their_statistics() {
        BuildingCheckImportSummary summary = BuildingCheckImportSummary.of(VERSION_ID, RESULT, 0, Optional.empty());

        assertThat(summary.anomalies()).isEqualTo(AnomalyStatistics.of(ANOMALIES));
        assertThat(summary.anomalies().unknownSourceValues()).containsExactly("abc");
        assertThat(summary.anomalies().geometryProblems()).containsExactly("Self-intersection");
    }

    @Test
    void given_version_deleted_count_and_cleanup_failure_when_summarised_then_all_are_kept() {
        BuildingCheckImportSummary summary =
                BuildingCheckImportSummary.of(VERSION_ID, RESULT, 3, Optional.of(CLEANUP_FAILURE));

        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
        assertThat(summary.deletedVersionCount()).isEqualTo(3);
        assertThat(summary.cleanupFailure()).contains(CLEANUP_FAILURE);
    }

    // --- of: building type and building age (#103) ---

    @Test
    void given_building_types_and_ages_when_summarised_then_areas_and_missing_values_are_counted_per_kind() {
        BuildingCheckReadResult buildings = new BuildingCheckReadResult(
                List.of(
                        berlinBlock("001001", new BuildingAge(Optional.empty())),
                        berlinBlock("001002", new BuildingAge(Optional.empty())),
                        berlinBlock("001003", new BuildingAge(Optional.of(BuildingAgeClass.BEFORE_1919))),
                        berlinBlock("001001", new BuildingType(Optional.empty())),
                        berlinBlock("001002", new BuildingType(Optional.of(BuildingTypeCategory.DETACHED_HOUSE)))),
                List.of());

        BuildingCheckImportSummary summary = BuildingCheckImportSummary.of(VERSION_ID, buildings, 0, Optional.empty());

        assertThat(summary.areaCounts()).containsExactly(entry(BUILDING_TYPE, 2), entry(BUILDING_AGE, 3));
        assertThat(summary.missingValueCounts()).containsExactly(entry(BUILDING_TYPE, 1), entry(BUILDING_AGE, 2));
    }

    @Test
    void given_unknown_mixed_and_no_residential_buildings_when_summarised_then_they_do_not_count_as_missing() {
        BuildingCheckReadResult buildings = new BuildingCheckReadResult(
                List.of(
                        berlinBlock("001001", new BuildingType(Optional.of(BuildingTypeCategory.UNKNOWN))),
                        berlinBlock("001001", new BuildingAge(Optional.of(BuildingAgeClass.MIXED))),
                        berlinBlock("001002", new BuildingAge(Optional.of(BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS)))),
                List.of());

        BuildingCheckImportSummary summary = BuildingCheckImportSummary.of(VERSION_ID, buildings, 0, Optional.empty());

        assertThat(summary.areaCounts()).containsExactly(entry(BUILDING_TYPE, 1), entry(BUILDING_AGE, 2));
        assertThat(summary.missingValueCounts()).containsExactly(entry(BUILDING_TYPE, 0), entry(BUILDING_AGE, 0));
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
        ImportReport report = BuildingCheckImportSummary.of(VERSION_ID, RESULT, 1, Optional.empty());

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

    private static ImportedBuildingCheckArea berlinBlock(String blockKey, BuildingCheckFact fact) {
        return new ImportedBuildingCheckArea(
                new BuildingCheckArea(City.BERLIN, new SourceReference("DS-BER-01", blockKey), fact),
                new AreaGeometry(new byte[] {1, 2, 3}, 25833));
    }

    private static ImportedBuildingCheckArea area(String areaKey, HeatPumpType type, OptionalInt share) {
        return new ImportedBuildingCheckArea(
                new BuildingCheckArea(
                        City.HAMBURG, new SourceReference("DS-HH-03", areaKey), new HeatPumpPotential(type, share)),
                new AreaGeometry(new byte[] {1, 2, 3}, 25832));
    }
}
