package de.heatscout.usecases.importing;

import java.util.List;
import java.util.Objects;

/** Result of reading a building check source: the imported areas and the anomalies found. */
public record BuildingCheckReadResult(List<ImportedBuildingCheckArea> areas, List<SourceAnomaly> anomalies) {

    public BuildingCheckReadResult {
        Objects.requireNonNull(areas, "areas must not be null");
        Objects.requireNonNull(anomalies, "anomalies must not be null");
        areas = List.copyOf(areas);
        anomalies = List.copyOf(anomalies);
    }
}
