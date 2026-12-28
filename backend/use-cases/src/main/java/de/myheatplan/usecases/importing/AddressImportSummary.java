package de.myheatplan.usecases.importing;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Summary of a successful address import run (US-201). It holds counts only and never a single address
 * (NFR-001).
 *
 * @param versionId id of the stored and activated data version
 * @param addressCount number of stored addresses
 * @param anomalyCountsByField number of skipped source features per source field, sorted by field
 * @param deletedVersionCount number of old data versions of the data set deleted after the activation
 * @param cleanupFailure message of the failure that stopped the deletion of old data versions, if any
 */
public record AddressImportSummary(
        long versionId,
        int addressCount,
        Map<String, Long> anomalyCountsByField,
        int deletedVersionCount,
        Optional<String> cleanupFailure)
        implements ImportReport {

    public AddressImportSummary {
        requireNotNegative(addressCount, "addressCount");
        Objects.requireNonNull(anomalyCountsByField, "anomalyCountsByField must not be null");
        requireNotNegative(deletedVersionCount, "deletedVersionCount");
        Objects.requireNonNull(cleanupFailure, "cleanupFailure must not be null");
        anomalyCountsByField = Collections.unmodifiableSortedMap(new TreeMap<>(anomalyCountsByField));
    }

    /** Summarises the outcome of the data version flow and the anomalies the source reported. */
    public static AddressImportSummary of(DataVersionOutcome outcome, List<SourceAnomaly> anomalies) {
        return new AddressImportSummary(
                outcome.versionId(),
                outcome.recordCount(),
                countAnomaliesByField(anomalies),
                outcome.deletedVersionCount(),
                outcome.cleanupFailure());
    }

    /**
     * One log line with the number of addresses, the anomalies per field, the number of deleted old data versions
     * and the cleanup failure, if any; keys and values of the anomalies are left out because they may identify an
     * address.
     */
    @Override
    public String toLogText() {
        return "Imported data version " + versionId + ": " + addressCount + " addresses, anomalies "
                + anomalyCountsByField + ", deleted " + deletedVersionCount + " old data versions"
                + cleanupFailure
                        .map(failure -> ", cleanup of old data versions failed: " + failure)
                        .orElse("");
    }

    private static Map<String, Long> countAnomaliesByField(List<SourceAnomaly> anomalies) {
        return anomalies.stream()
                .collect(Collectors.groupingBy(SourceAnomaly::field, TreeMap::new, Collectors.counting()));
    }

    private static void requireNotNegative(int count, String name) {
        if (count < 0) {
            throw new IllegalArgumentException(name + " must not be negative but was " + count);
        }
    }
}
