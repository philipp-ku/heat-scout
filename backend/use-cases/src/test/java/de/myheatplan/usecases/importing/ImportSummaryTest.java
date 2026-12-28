package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.entry;

import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ImportSummaryTest {

    private static final long VERSION_ID = 7L;
    private static final String MISSING_LAYER = "aa_waermeversorgungsgeb_2045";
    /** Validation messages of JTS, as reported by the sources for invalid geometries. */
    private static final String RING_SELF_INTERSECTION = "Ring Self-intersection";

    private static final String TOO_FEW_POINTS = "Too few distinct points in geometry component";

    private static final String CLEANUP_FAILURE = "connection lost";

    // --- of: counts (#25 criterion 1 and 4) ---

    @Test
    void given_a_deleted_version_count_and_a_cleanup_failure_when_summarised_then_both_are_kept() {
        ImportSummary summary = ImportSummary.of(
                VERSION_ID,
                new SourceReadResult(List.of(fiveYearArea("k1")), List.of()),
                3,
                Optional.of(CLEANUP_FAILURE));

        assertThat(summary.deletedVersionCount()).isEqualTo(3);
        assertThat(summary.cleanupFailure()).contains(CLEANUP_FAILURE);
    }

    @Test
    void given_a_result_when_summarised_then_the_version_id_is_kept() {
        ImportSummary summary = ImportSummary.of(
                VERSION_ID, new SourceReadResult(List.of(fiveYearArea("k1")), List.of()), 0, Optional.empty());

        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
    }

    @Test
    void given_several_areas_when_summarised_then_areas_and_statements_over_all_areas_are_counted() {
        SourceReadResult result = new SourceReadResult(
                List.of(fiveYearArea("k1"), fiveYearArea("k2"), twoStatementArea("k3")), List.of());

        ImportSummary summary = ImportSummary.of(VERSION_ID, result, 0, Optional.empty());

        assertThat(summary.areaCount()).isEqualTo(3);
        assertThat(summary.statementCount()).isEqualTo(12);
    }

    // --- of: unknown source values (#25 criterion 4) ---

    @Test
    void given_unknown_values_with_a_duplicate_when_summarised_then_they_are_distinct_and_sorted() {
        SourceReadResult result = new SourceReadResult(
                List.of(fiveYearArea("k1")),
                List.of(
                        new SourceAnomaly("k1", "wvg_2035", "Neue Kategorie"),
                        new SourceAnomaly("k2", "wvg_2030", "Alte Kategorie"),
                        new SourceAnomaly("k3", "wvg_2035", "Neue Kategorie")));

        ImportSummary summary = ImportSummary.of(VERSION_ID, result, 0, Optional.empty());

        assertThat(summary.unknownSourceValues()).containsExactly("Alte Kategorie", "Neue Kategorie");
    }

    @Test
    void given_an_anomaly_with_the_missing_marker_when_summarised_then_it_is_not_an_unknown_value() {
        SourceReadResult result = new SourceReadResult(
                List.of(fiveYearArea("k1")),
                List.of(
                        new SourceAnomaly("k1", MISSING_LAYER, SourceAnomaly.MISSING),
                        new SourceAnomaly("k2", "wvg_2045_diff", "Neues Netzgebiet")));

        ImportSummary summary = ImportSummary.of(VERSION_ID, result, 0, Optional.empty());

        assertThat(summary.unknownSourceValues()).containsExactly("Neues Netzgebiet");
    }

    @Test
    void given_missing_and_unknown_anomalies_when_summarised_then_all_are_counted_per_field_sorted_by_field() {
        SourceReadResult result = new SourceReadResult(
                List.of(fiveYearArea("k1")),
                List.of(
                        new SourceAnomaly("k1", "wvg_2035", "Neue Kategorie"),
                        new SourceAnomaly("k2", MISSING_LAYER, SourceAnomaly.MISSING),
                        new SourceAnomaly("k3", "wvg_2035", "Andere Kategorie"),
                        new SourceAnomaly("k4", "wvg_2030", "Neue Kategorie")));

        ImportSummary summary = ImportSummary.of(VERSION_ID, result, 0, Optional.empty());

        assertThat(summary.anomalyCountsByField())
                .containsExactly(entry(MISSING_LAYER, 1L), entry("wvg_2030", 1L), entry("wvg_2035", 2L));
    }

    @Test
    void given_an_empty_result_when_summarised_then_counts_are_zero_and_collections_empty() {
        ImportSummary summary =
                ImportSummary.of(VERSION_ID, new SourceReadResult(List.of(), List.of()), 0, Optional.empty());

        assertThat(summary.areaCount()).isZero();
        assertThat(summary.statementCount()).isZero();
        assertThat(summary.unknownSourceValues()).isEmpty();
        assertThat(summary.geometryProblems()).isEmpty();
        assertThat(summary.anomalyCountsByField()).isEmpty();
    }

    // --- of: geometry problems in their own list (#57 criterion 1) ---

    @Test
    void given_only_geometry_anomalies_when_summarised_then_their_reasons_are_geometry_problems_not_unknown_values() {
        SourceReadResult result = new SourceReadResult(
                List.of(fiveYearArea("k1")),
                List.of(new SourceAnomaly("k1", SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION)));

        ImportSummary summary = ImportSummary.of(VERSION_ID, result, 0, Optional.empty());

        assertThat(summary.unknownSourceValues()).isEmpty();
        assertThat(summary.geometryProblems()).containsExactly(RING_SELF_INTERSECTION);
    }

    @Test
    void given_geometry_and_unknown_value_anomalies_when_summarised_then_each_lands_in_its_own_list() {
        SourceReadResult result = new SourceReadResult(
                List.of(fiveYearArea("k1")),
                List.of(
                        new SourceAnomaly("k1", "empfehlung", "Neue Kategorie"),
                        new SourceAnomaly("k1", SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION),
                        new SourceAnomaly("k2", "wvg_2035", "Alte Kategorie")));

        ImportSummary summary = ImportSummary.of(VERSION_ID, result, 0, Optional.empty());

        assertThat(summary.unknownSourceValues()).containsExactly("Alte Kategorie", "Neue Kategorie");
        assertThat(summary.geometryProblems()).containsExactly(RING_SELF_INTERSECTION);
    }

    @Test
    void given_geometry_anomalies_with_a_duplicate_reason_when_summarised_then_the_reasons_are_distinct_and_sorted() {
        SourceReadResult result = new SourceReadResult(
                List.of(fiveYearArea("k1")),
                List.of(
                        new SourceAnomaly("k1", SourceAnomaly.GEOMETRY_FIELD, TOO_FEW_POINTS),
                        new SourceAnomaly("k2", SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION),
                        new SourceAnomaly("k3", SourceAnomaly.GEOMETRY_FIELD, TOO_FEW_POINTS)));

        ImportSummary summary = ImportSummary.of(VERSION_ID, result, 0, Optional.empty());

        assertThat(summary.geometryProblems()).containsExactly(RING_SELF_INTERSECTION, TOO_FEW_POINTS);
    }

    @Test
    void given_a_missing_marker_and_a_geometry_anomaly_when_summarised_then_the_marker_is_in_neither_list() {
        SourceReadResult result = new SourceReadResult(
                List.of(fiveYearArea("k1")),
                List.of(
                        new SourceAnomaly("k1", MISSING_LAYER, SourceAnomaly.MISSING),
                        new SourceAnomaly("k2", SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION)));

        ImportSummary summary = ImportSummary.of(VERSION_ID, result, 0, Optional.empty());

        assertThat(summary.unknownSourceValues()).isEmpty();
        assertThat(summary.geometryProblems()).containsExactly(RING_SELF_INTERSECTION);
    }

    @Test
    void given_geometry_anomalies_when_summarised_then_they_are_still_counted_under_the_geometry_field() {
        SourceReadResult result = new SourceReadResult(
                List.of(fiveYearArea("k1")),
                List.of(
                        new SourceAnomaly("k1", SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION),
                        new SourceAnomaly("k2", SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION)));

        ImportSummary summary = ImportSummary.of(VERSION_ID, result, 0, Optional.empty());

        assertThat(summary.anomalyCountsByField()).containsExactly(entry(SourceAnomaly.GEOMETRY_FIELD, 2L));
    }

    // --- compact constructor ---

    @Test
    void given_valid_values_when_created_then_all_are_kept() {
        ImportSummary summary = new ImportSummary(
                VERSION_ID,
                3,
                15,
                List.of("x"),
                List.of(RING_SELF_INTERSECTION),
                Map.of("wvg_2030", 1L),
                2,
                Optional.of(CLEANUP_FAILURE));

        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
        assertThat(summary.areaCount()).isEqualTo(3);
        assertThat(summary.statementCount()).isEqualTo(15);
        assertThat(summary.unknownSourceValues()).containsExactly("x");
        assertThat(summary.geometryProblems()).containsExactly(RING_SELF_INTERSECTION);
        assertThat(summary.anomalyCountsByField()).containsExactly(entry("wvg_2030", 1L));
        assertThat(summary.deletedVersionCount()).isEqualTo(2);
        assertThat(summary.cleanupFailure()).contains(CLEANUP_FAILURE);
    }

    // --- compact constructor: deleted old data versions and cleanup failure (#58) ---

    @Test
    void given_a_negative_deleted_version_count_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        new ImportSummary(VERSION_ID, 0, 0, List.of(), List.of(), Map.of(), -1, Optional.empty()));
    }

    @Test
    void given_a_null_cleanup_failure_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportSummary(VERSION_ID, 0, 0, List.of(), List.of(), Map.of(), 0, null));
    }

    @Test
    void given_no_deleted_versions_and_no_cleanup_failure_when_created_then_both_are_kept() {
        ImportSummary summary =
                new ImportSummary(VERSION_ID, 0, 0, List.of(), List.of(), Map.of(), 0, Optional.empty());

        assertThat(summary.deletedVersionCount()).isZero();
        assertThat(summary.cleanupFailure()).isEmpty();
    }

    @Test
    void given_a_negative_area_count_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        new ImportSummary(VERSION_ID, -1, 0, List.of(), List.of(), Map.of(), 0, Optional.empty()));
    }

    @Test
    void given_a_negative_statement_count_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        new ImportSummary(VERSION_ID, 0, -1, List.of(), List.of(), Map.of(), 0, Optional.empty()));
    }

    @Test
    void given_null_unknown_source_values_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportSummary(VERSION_ID, 0, 0, null, List.of(), Map.of(), 0, Optional.empty()));
    }

    @Test
    void given_null_geometry_problems_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportSummary(VERSION_ID, 0, 0, List.of(), null, Map.of(), 0, Optional.empty()));
    }

    @Test
    void given_null_anomaly_counts_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportSummary(VERSION_ID, 0, 0, List.of(), List.of(), null, 0, Optional.empty()));
    }

    @Test
    void given_the_inputs_are_changed_after_creation_when_reading_then_the_changes_are_not_visible() {
        List<String> values = new ArrayList<>(List.of("x"));
        List<String> problems = new ArrayList<>(List.of(RING_SELF_INTERSECTION));
        Map<String, Long> counts = new LinkedHashMap<>(Map.of("wvg_2030", 1L));
        ImportSummary summary = new ImportSummary(VERSION_ID, 1, 5, values, problems, counts, 0, Optional.empty());

        values.add("y");
        problems.add(TOO_FEW_POINTS);
        counts.put("wvg_2035", 2L);

        assertThat(summary.unknownSourceValues()).containsExactly("x");
        assertThat(summary.geometryProblems()).containsExactly(RING_SELF_INTERSECTION);
        assertThat(summary.anomalyCountsByField()).containsExactly(entry("wvg_2030", 1L));
    }

    @Test
    void given_a_summary_when_modifying_its_collections_then_it_fails() {
        ImportSummary summary = new ImportSummary(
                VERSION_ID,
                1,
                5,
                new ArrayList<>(List.of("x")),
                new ArrayList<>(List.of(RING_SELF_INTERSECTION)),
                new LinkedHashMap<>(Map.of("f", 1L)),
                0,
                Optional.empty());

        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> summary.unknownSourceValues().add("y"));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> summary.geometryProblems().add(TOO_FEW_POINTS));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> summary.anomalyCountsByField().put("g", 2L));
    }

    @Test
    void given_anomaly_counts_in_any_order_when_created_then_they_are_iterated_by_field_name() {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("wvg_2035", 2L);
        counts.put("ad_waermeversorgungsgeb_2030", 1L);
        counts.put("wvg_2030", 3L);

        ImportSummary summary = new ImportSummary(VERSION_ID, 1, 5, List.of(), List.of(), counts, 0, Optional.empty());

        assertThat(summary.anomalyCountsByField().keySet())
                .containsExactly("ad_waermeversorgungsgeb_2030", "wvg_2030", "wvg_2035");
    }

    // --- toLogText (#25 criterion 4) ---

    @Test
    void
            given_a_filled_summary_when_rendered_as_log_text_then_it_is_one_line_with_counts_values_geometry_problems_and_anomalies() {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("wvg_2030", 1L);
        counts.put("ad_waermeversorgungsgeb_2030", 2L);
        counts.put(SourceAnomaly.GEOMETRY_FIELD, 1L);
        ImportSummary summary = new ImportSummary(
                7L, 3, 15, List.of("x", "y"), List.of(RING_SELF_INTERSECTION), counts, 2, Optional.empty());

        assertThat(summary.toLogText())
                .isEqualTo("Imported data version 7: 3 areas, 15 statements, unknown source values [x, y], "
                        + "geometry problems [Ring Self-intersection], "
                        + "anomalies {ad_waermeversorgungsgeb_2030=2, geometry=1, wvg_2030=1}, "
                        + "deleted 2 old data versions");
    }

    @Test
    void given_a_cleanup_failure_when_rendered_as_log_text_then_the_failure_message_follows_the_deleted_count() {
        ImportSummary summary =
                new ImportSummary(7L, 3, 15, List.of(), List.of(), Map.of(), 0, Optional.of(CLEANUP_FAILURE));

        assertThat(summary.toLogText())
                .isEqualTo("Imported data version 7: 3 areas, 15 statements, unknown source values [], "
                        + "geometry problems [], anomalies {}, deleted 0 old data versions, "
                        + "cleanup of old data versions failed: connection lost");
    }

    @Test
    void given_an_empty_summary_when_rendered_as_log_text_then_empty_brackets_are_shown() {
        ImportSummary summary = new ImportSummary(1L, 0, 0, List.of(), List.of(), Map.of(), 0, Optional.empty());

        assertThat(summary.toLogText())
                .isEqualTo("Imported data version 1: 0 areas, 0 statements, unknown source values [], "
                        + "geometry problems [], anomalies {}, deleted 0 old data versions");
    }

    // --- test data ---

    private static ImportedArea fiveYearArea(String areaKey) {
        return importedArea(
                areaKey,
                List.of(
                        baseYear(2025, HeatSupplyCategory.HEAT_NETWORK_EXISTING),
                        new SupplyStatement(
                                StatementKind.BASE_YEAR,
                                Year.of(2030),
                                HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                                Optional.of(HeatSupplyQualifier.HIGH_SUITABILITY),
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
                                Optional.of(NetworkKind.DISTRICT_HEATING_EXTENSION))));
    }

    private static ImportedArea twoStatementArea(String areaKey) {
        return importedArea(
                areaKey,
                List.of(
                        baseYear(2025, HeatSupplyCategory.DECENTRALISED),
                        baseYear(2045, HeatSupplyCategory.NO_INFORMATION)));
    }

    private static SupplyStatement baseYear(int year, HeatSupplyCategory category) {
        return new SupplyStatement(
                StatementKind.BASE_YEAR, Year.of(year), category, Optional.empty(), Optional.empty(), Optional.empty());
    }

    private static ImportedArea importedArea(String areaKey, List<SupplyStatement> outlook) {
        return new ImportedArea(
                new HeatSupplyArea(City.BERLIN, new SourceReference("DS-BER-01", areaKey), outlook),
                new AreaGeometry(new byte[] {1, 2, 3}, 25833));
    }
}
