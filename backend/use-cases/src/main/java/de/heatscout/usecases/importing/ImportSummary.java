package de.heatscout.usecases.importing;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Summary of a successful import run.
 *
 * @param versionId id of the stored and activated data version
 * @param areaCount number of stored areas
 * @param statementCount number of stored supply statements over all areas
 * @param unknownSourceValues distinct unknown source values, sorted ascending
 * @param anomalyCountsByField number of anomalies per source field, sorted by field
 */
public record ImportSummary(
        long versionId,
        int areaCount,
        int statementCount,
        List<String> unknownSourceValues,
        Map<String, Long> anomalyCountsByField) {

    public ImportSummary {
        requireNotNegative(areaCount, "areaCount");
        requireNotNegative(statementCount, "statementCount");
        Objects.requireNonNull(unknownSourceValues, "unknownSourceValues must not be null");
        Objects.requireNonNull(anomalyCountsByField, "anomalyCountsByField must not be null");
        unknownSourceValues = List.copyOf(unknownSourceValues);
        anomalyCountsByField = Collections.unmodifiableSortedMap(new TreeMap<>(anomalyCountsByField));
    }

    /** Summarises the result of reading a source that was stored as the given data version. */
    public static ImportSummary of(long versionId, SourceReadResult result) {
        return new ImportSummary(
                versionId,
                result.areas().size(),
                countStatements(result.areas()),
                unknownSourceValues(result.anomalies()),
                countAnomaliesByField(result.anomalies()));
    }

    /** One log line with the counts, the unknown source values and the anomalies per field. */
    public String toLogText() {
        return "Imported data version " + versionId + ": " + areaCount + " areas, " + statementCount
                + " statements, unknown source values " + unknownSourceValues + ", anomalies "
                + anomalyCountsByField;
    }

    private static int countStatements(List<ImportedArea> areas) {
        return areas.stream()
                .mapToInt(imported -> imported.area().outlook().size())
                .sum();
    }

    private static List<String> unknownSourceValues(List<SourceAnomaly> anomalies) {
        return anomalies.stream()
                .map(SourceAnomaly::value)
                .filter(value -> !SourceAnomaly.MISSING.equals(value))
                .distinct()
                .sorted()
                .toList();
    }

    private static SortedMap<String, Long> countAnomaliesByField(List<SourceAnomaly> anomalies) {
        return anomalies.stream()
                .collect(Collectors.groupingBy(SourceAnomaly::field, TreeMap::new, Collectors.counting()));
    }

    private static void requireNotNegative(int count, String name) {
        if (count < 0) {
            throw new IllegalArgumentException(name + " must not be negative but was " + count);
        }
    }
}
