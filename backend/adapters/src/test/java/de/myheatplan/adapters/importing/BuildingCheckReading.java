package de.myheatplan.adapters.importing;

import de.myheatplan.usecases.importing.BuildingCheckSource;
import de.myheatplan.usecases.importing.ImportedBuildingCheckArea;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.util.ArrayList;
import java.util.List;

/**
 * Test support: everything a building check source handed over in one complete read (#146). Not production code.
 *
 * @param batches the batches in the order they were handed over
 * @param anomalies the returned anomalies
 */
public record BuildingCheckReading(List<List<ImportedBuildingCheckArea>> batches, List<SourceAnomaly> anomalies) {

    public static BuildingCheckReading of(BuildingCheckSource source) {
        List<List<ImportedBuildingCheckArea>> batches = new ArrayList<>();
        List<SourceAnomaly> anomalies = source.read(batches::add);
        return new BuildingCheckReading(batches, anomalies);
    }

    /** The areas of all batches in the order they were handed over. */
    public List<ImportedBuildingCheckArea> areas() {
        return batches.stream().flatMap(List::stream).toList();
    }
}
