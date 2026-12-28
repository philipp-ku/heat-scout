package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.entry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The anomaly part of the import summaries, extracted from {@link ImportSummary} (#102). */
class AnomalyStatisticsTest {

    private static final String VALUE_FIELD = "potenzial_erdwaermepumpen";
    private static final String MISSING_LAYER = "luftwaermepumpenpotenzial";
    private static final String RING_SELF_INTERSECTION = "Ring Self-intersection";
    private static final String TOO_FEW_POINTS = "Too few distinct points in geometry component";

    // --- of ---

    @Test
    void given_unknown_values_with_a_duplicate_when_counted_then_they_are_distinct_and_sorted() {
        AnomalyStatistics statistics = AnomalyStatistics.of(List.of(
                new SourceAnomaly("k1", VALUE_FIELD, "abc"),
                new SourceAnomaly("k2", VALUE_FIELD, "101"),
                new SourceAnomaly("k3", VALUE_FIELD, "abc")));

        assertThat(statistics.unknownSourceValues()).containsExactly("101", "abc");
        assertThat(statistics.geometryProblems()).isEmpty();
    }

    @Test
    void given_geometry_anomalies_with_a_duplicate_when_counted_then_the_reasons_are_distinct_sorted_and_no_values() {
        AnomalyStatistics statistics = AnomalyStatistics.of(List.of(
                new SourceAnomaly("k1", SourceAnomaly.GEOMETRY_FIELD, TOO_FEW_POINTS),
                new SourceAnomaly("k2", SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION),
                new SourceAnomaly("k3", SourceAnomaly.GEOMETRY_FIELD, TOO_FEW_POINTS)));

        assertThat(statistics.geometryProblems()).containsExactly(RING_SELF_INTERSECTION, TOO_FEW_POINTS);
        assertThat(statistics.unknownSourceValues()).isEmpty();
    }

    @Test
    void given_a_missing_marker_when_counted_then_it_is_counted_by_field_but_in_neither_list() {
        AnomalyStatistics statistics =
                AnomalyStatistics.of(List.of(new SourceAnomaly("k1", MISSING_LAYER, SourceAnomaly.MISSING)));

        assertThat(statistics.unknownSourceValues()).isEmpty();
        assertThat(statistics.geometryProblems()).isEmpty();
        assertThat(statistics.countsByField()).containsExactly(entry(MISSING_LAYER, 1L));
    }

    @Test
    void given_anomalies_of_several_fields_when_counted_then_all_are_counted_per_field_sorted_by_field() {
        AnomalyStatistics statistics = AnomalyStatistics.of(List.of(
                new SourceAnomaly("k1", VALUE_FIELD, "abc"),
                new SourceAnomaly("k2", MISSING_LAYER, SourceAnomaly.MISSING),
                new SourceAnomaly("k3", VALUE_FIELD, "abc"),
                new SourceAnomaly("k4", SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION)));

        assertThat(statistics.countsByField())
                .containsExactly(
                        entry(SourceAnomaly.GEOMETRY_FIELD, 1L), entry(MISSING_LAYER, 1L), entry(VALUE_FIELD, 2L));
    }

    @Test
    void given_no_anomalies_when_counted_then_everything_is_empty() {
        AnomalyStatistics statistics = AnomalyStatistics.of(List.of());

        assertThat(statistics.unknownSourceValues()).isEmpty();
        assertThat(statistics.geometryProblems()).isEmpty();
        assertThat(statistics.countsByField()).isEmpty();
    }

    // --- compact constructor ---

    @Test
    void given_null_unknown_source_values_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new AnomalyStatistics(null, List.of(), Map.of()));
    }

    @Test
    void given_null_geometry_problems_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new AnomalyStatistics(List.of(), null, Map.of()));
    }

    @Test
    void given_null_counts_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new AnomalyStatistics(List.of(), List.of(), null));
    }

    @Test
    void given_the_inputs_are_changed_after_creation_when_reading_then_the_changes_are_not_visible() {
        List<String> values = new ArrayList<>(List.of("abc"));
        List<String> problems = new ArrayList<>(List.of(RING_SELF_INTERSECTION));
        Map<String, Long> counts = new LinkedHashMap<>(Map.of(VALUE_FIELD, 1L));
        AnomalyStatistics statistics = new AnomalyStatistics(values, problems, counts);

        values.add("101");
        problems.add(TOO_FEW_POINTS);
        counts.put(MISSING_LAYER, 2L);

        assertThat(statistics.unknownSourceValues()).containsExactly("abc");
        assertThat(statistics.geometryProblems()).containsExactly(RING_SELF_INTERSECTION);
        assertThat(statistics.countsByField()).containsExactly(entry(VALUE_FIELD, 1L));
    }

    @Test
    void given_statistics_when_modifying_their_collections_then_it_fails() {
        AnomalyStatistics statistics = new AnomalyStatistics(
                new ArrayList<>(List.of("abc")),
                new ArrayList<>(List.of(RING_SELF_INTERSECTION)),
                new LinkedHashMap<>(Map.of(VALUE_FIELD, 1L)));

        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> statistics.unknownSourceValues().add("101"));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> statistics.geometryProblems().add(TOO_FEW_POINTS));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> statistics.countsByField().put(MISSING_LAYER, 2L));
    }

    @Test
    void given_counts_in_any_order_when_created_then_they_are_iterated_by_field_name() {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put(VALUE_FIELD, 2L);
        counts.put(SourceAnomaly.GEOMETRY_FIELD, 1L);
        counts.put(MISSING_LAYER, 3L);

        AnomalyStatistics statistics = new AnomalyStatistics(List.of(), List.of(), counts);

        assertThat(statistics.countsByField().keySet())
                .containsExactly(SourceAnomaly.GEOMETRY_FIELD, MISSING_LAYER, VALUE_FIELD);
    }
}
