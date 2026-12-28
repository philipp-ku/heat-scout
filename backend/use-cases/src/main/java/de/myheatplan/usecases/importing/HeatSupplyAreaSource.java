package de.myheatplan.usecases.importing;

/** Port to a data source that delivers the heat supply areas of a city with their geometries. */
public interface HeatSupplyAreaSource {

    /**
     * Reads all heat supply areas of the source.
     *
     * @return the areas and the anomalies found in the source
     * @throws HeatSupplySourceException if the source cannot be read completely
     */
    SourceReadResult read();
}
