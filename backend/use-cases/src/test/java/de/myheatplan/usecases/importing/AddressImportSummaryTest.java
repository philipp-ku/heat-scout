package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.entry;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Unit test of the summary of a successful address import run (#69): the number of stored addresses, the number of
 * skipped features per source field and the outcome of the cleanup. It never contains a single address (NFR-001,
 * #69 criterion 5).
 */
class AddressImportSummaryTest {

    private static final long VERSION_ID = 7L;

    // --- of ---

    @Test
    void given_an_outcome_and_anomalies_when_summarised_then_the_counts_come_from_the_outcome() {
        DataVersionOutcome outcome = new DataVersionOutcome(VERSION_ID, 3, 2, Optional.empty());

        AddressImportSummary summary = AddressImportSummary.of(outcome, List.of());

        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
        assertThat(summary.addressCount()).isEqualTo(3);
        assertThat(summary.deletedVersionCount()).isEqualTo(2);
        assertThat(summary.cleanupFailure()).isEmpty();
        assertThat(summary.anomalyCountsByField()).isEmpty();
    }

    @Test
    void given_anomalies_of_several_fields_when_summarised_then_they_are_counted_per_field_sorted_by_field() {
        DataVersionOutcome outcome = new DataVersionOutcome(VERSION_ID, 3, 0, Optional.empty());
        List<SourceAnomaly> anomalies = List.of(
                new SourceAnomaly("0000000009", "strnam", SourceAnomaly.MISSING),
                new SourceAnomaly("0000000005", "hausnr", SourceAnomaly.MISSING),
                new SourceAnomaly("0000000007", "strnam", SourceAnomaly.MISSING));

        AddressImportSummary summary = AddressImportSummary.of(outcome, anomalies);

        assertThat(summary.anomalyCountsByField()).containsExactly(entry("hausnr", 1L), entry("strnam", 2L));
    }

    @Test
    void given_an_outcome_with_a_cleanup_failure_when_summarised_then_the_summary_carries_it() {
        DataVersionOutcome outcome = new DataVersionOutcome(VERSION_ID, 3, 0, Optional.of("connection lost"));

        AddressImportSummary summary = AddressImportSummary.of(outcome, List.of());

        assertThat(summary.cleanupFailure()).contains("connection lost");
    }

    // --- toLogText ---

    @Test
    void given_a_filled_summary_when_rendered_as_log_text_then_it_is_one_line_with_counts_and_anomalies_per_field() {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("strnam", 2L);
        counts.put("hausnr", 1L);
        AddressImportSummary summary = new AddressImportSummary(VERSION_ID, 404_378, counts, 1, Optional.empty());

        assertThat(summary.toLogText())
                .isEqualTo("Imported data version 7: 404378 addresses, anomalies {hausnr=1, strnam=2}, "
                        + "deleted 1 old data versions");
    }

    @Test
    void given_a_cleanup_failure_when_rendered_as_log_text_then_the_failure_message_follows_the_deleted_count() {
        AddressImportSummary summary =
                new AddressImportSummary(VERSION_ID, 3, Map.of(), 0, Optional.of("connection lost"));

        assertThat(summary.toLogText())
                .isEqualTo("Imported data version 7: 3 addresses, anomalies {}, deleted 0 old data versions, "
                        + "cleanup of old data versions failed: connection lost");
    }

    @Test
    void given_anomalies_with_keys_and_values_when_rendered_as_log_text_then_neither_keys_nor_values_are_logged() {
        DataVersionOutcome outcome = new DataVersionOutcome(VERSION_ID, 3, 0, Optional.empty());
        AddressImportSummary summary = AddressImportSummary.of(
                outcome, List.of(new SourceAnomaly("0000144008", "postleit", "Rathausstraße 15")));

        assertThat(summary.toLogText()).doesNotContain("0000144008", "Rathausstraße", "15 ");
    }

    @Test
    void given_a_summary_then_it_is_an_import_report() {
        assertThat(new AddressImportSummary(VERSION_ID, 3, Map.of(), 0, Optional.empty()))
                .isInstanceOf(ImportReport.class);
    }

    // --- constructor ---

    @Test
    void given_a_negative_address_count_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AddressImportSummary(VERSION_ID, -1, Map.of(), 0, Optional.empty()));
    }

    @Test
    void given_a_negative_deleted_version_count_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AddressImportSummary(VERSION_ID, 0, Map.of(), -1, Optional.empty()));
    }

    @Test
    void given_null_anomaly_counts_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new AddressImportSummary(VERSION_ID, 0, null, 0, Optional.empty()));
    }

    @Test
    void given_a_null_cleanup_failure_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new AddressImportSummary(VERSION_ID, 0, Map.of(), 0, null));
    }

    @Test
    void given_a_summary_when_modifying_its_anomaly_counts_then_it_fails_and_the_source_map_is_not_shared() {
        Map<String, Long> counts = new LinkedHashMap<>(Map.of("strnam", 1L));
        AddressImportSummary summary = new AddressImportSummary(VERSION_ID, 1, counts, 0, Optional.empty());

        counts.put("hausnr", 2L);

        assertThat(summary.anomalyCountsByField()).containsExactly(entry("strnam", 1L));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> summary.anomalyCountsByField().put("ot_name", 1L));
    }
}
