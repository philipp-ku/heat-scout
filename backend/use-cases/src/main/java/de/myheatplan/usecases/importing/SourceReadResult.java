package de.myheatplan.usecases.importing;

import java.util.List;
import java.util.Objects;

/** Result of reading a heat supply source: the imported areas and the anomalies found. */
public record SourceReadResult(List<ImportedArea> areas, List<SourceAnomaly> anomalies) {

    public SourceReadResult {
        Objects.requireNonNull(areas, "areas must not be null");
        Objects.requireNonNull(anomalies, "anomalies must not be null");
        areas = List.copyOf(areas);
        anomalies = List.copyOf(anomalies);
    }
}
