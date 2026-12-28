package de.myheatplan.usecases.importing;

import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Summary of a successful building check import run.
 *
 * @param versionId id of the stored and activated data version
 * @param areaCounts number of stored areas per kind, in the order of the kinds
 * @param missingValueCounts number of stored areas without a value per kind, in the order of the kinds; 0 for a kind
 *     whose areas all have a value
 * @param anomalies statistics of the anomalies the source reported
 * @param deletedVersionCount number of old data versions of the data set deleted after the activation
 * @param cleanupFailure message of the failure that stopped the deletion of old data versions, if any
 */
public record BuildingCheckImportSummary(
        long versionId,
        Map<BuildingCheckKind, Integer> areaCounts,
        Map<BuildingCheckKind, Integer> missingValueCounts,
        AnomalyStatistics anomalies,
        int deletedVersionCount,
        Optional<String> cleanupFailure)
        implements ImportReport {

    public BuildingCheckImportSummary {
        Objects.requireNonNull(areaCounts, "areaCounts must not be null");
        Objects.requireNonNull(missingValueCounts, "missingValueCounts must not be null");
        Objects.requireNonNull(anomalies, "anomalies must not be null");
        Objects.requireNonNull(cleanupFailure, "cleanupFailure must not be null");
        if (deletedVersionCount < 0) {
            throw new IllegalArgumentException(
                    "deletedVersionCount must not be negative but was " + deletedVersionCount);
        }
        areaCounts = Collections.unmodifiableSortedMap(new TreeMap<>(areaCounts));
        missingValueCounts = Collections.unmodifiableSortedMap(new TreeMap<>(missingValueCounts));
    }

    /** Summarises a run from its outcome, the counts of all its batches and the anomalies of the source. */
    public static BuildingCheckImportSummary of(
            DataVersionOutcome outcome,
            Map<BuildingCheckKind, Integer> areaCounts,
            Map<BuildingCheckKind, Integer> missingValueCounts,
            List<SourceAnomaly> anomalies) {
        return new BuildingCheckImportSummary(
                outcome.versionId(),
                areaCounts,
                missingValueCounts,
                AnomalyStatistics.of(anomalies),
                outcome.deletedVersionCount(),
                outcome.cleanupFailure());
    }

    /**
     * One log line with the areas and missing values per kind, the anomalies, the number of deleted old data
     * versions and the cleanup failure, if any.
     */
    @Override
    public String toLogText() {
        return "Imported data version " + versionId + ": areas " + areaCounts + ", missing values "
                + missingValueCounts + ", " + anomalies.toLogText() + ", deleted " + deletedVersionCount
                + " old data versions"
                + cleanupFailure
                        .map(failure -> ", cleanup of old data versions failed: " + failure)
                        .orElse("");
    }
}
