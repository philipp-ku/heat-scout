package de.myheatplan.usecases.importing;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Statistics of the anomalies of one import run, without the keys of the affected areas.
 *
 * @param unknownSourceValues distinct unknown source values, sorted ascending
 * @param geometryProblems distinct validation messages of invalid source geometries, sorted ascending
 * @param countsByField number of anomalies per source field, sorted by field
 */
public record AnomalyStatistics(
        List<String> unknownSourceValues, List<String> geometryProblems, Map<String, Long> countsByField) {

    public AnomalyStatistics {
        Objects.requireNonNull(unknownSourceValues, "unknownSourceValues must not be null");
        Objects.requireNonNull(geometryProblems, "geometryProblems must not be null");
        Objects.requireNonNull(countsByField, "countsByField must not be null");
        unknownSourceValues = List.copyOf(unknownSourceValues);
        geometryProblems = List.copyOf(geometryProblems);
        countsByField = Collections.unmodifiableSortedMap(new TreeMap<>(countsByField));
    }

    /** Counts the given anomalies; {@link SourceAnomaly#MISSING} is counted by field but is no unknown value. */
    public static AnomalyStatistics of(List<SourceAnomaly> anomalies) {
        return new AnomalyStatistics(
                distinctSortedValues(anomalies, AnomalyStatistics::isUnknownValue),
                distinctSortedValues(anomalies, AnomalyStatistics::isGeometryProblem),
                countByField(anomalies));
    }

    /** The part of the log line of an import that describes the anomalies. */
    String toLogText() {
        return "unknown source values " + unknownSourceValues + ", geometry problems " + geometryProblems
                + ", anomalies " + countsByField;
    }

    private static boolean isUnknownValue(SourceAnomaly anomaly) {
        return !isGeometryProblem(anomaly) && !SourceAnomaly.MISSING.equals(anomaly.value());
    }

    private static boolean isGeometryProblem(SourceAnomaly anomaly) {
        return SourceAnomaly.GEOMETRY_FIELD.equals(anomaly.field());
    }

    private static List<String> distinctSortedValues(List<SourceAnomaly> anomalies, Predicate<SourceAnomaly> filter) {
        return anomalies.stream()
                .filter(filter)
                .map(SourceAnomaly::value)
                .distinct()
                .sorted()
                .toList();
    }

    private static Map<String, Long> countByField(List<SourceAnomaly> anomalies) {
        return anomalies.stream().collect(Collectors.groupingBy(SourceAnomaly::field, Collectors.counting()));
    }
}
