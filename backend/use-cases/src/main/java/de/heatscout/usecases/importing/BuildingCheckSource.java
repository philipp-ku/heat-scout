package de.heatscout.usecases.importing;

/** Port to a data source that delivers building check areas of a city with their geometries (ADR-0015). */
public interface BuildingCheckSource {

    /**
     * Reads all building check areas of the source.
     *
     * @return the areas and the anomalies found in the source
     * @throws HeatSupplySourceException if the source cannot be read completely
     */
    BuildingCheckReadResult read();
}
