package de.myheatplan.usecases.importing;

import java.util.List;
import java.util.function.Consumer;

/** Port to a data source that delivers building check areas of a city with their geometries (ADR-0015). */
public interface BuildingCheckSource {

    /**
     * Reads all building check areas of the source and hands them over batch by batch, so that not all areas need to
     * be held in memory at once. An exception of the consumer stops reading and propagates unchanged.
     *
     * @param batchConsumer receives the areas, one batch after the other
     * @return the anomalies found in the source
     * @throws HeatSupplySourceException if the source cannot be read completely
     */
    List<SourceAnomaly> read(Consumer<List<ImportedBuildingCheckArea>> batchConsumer);
}
