package de.myheatplan.usecases.importing;

import java.util.List;
import java.util.function.Consumer;

/** Port to a data source that delivers the addresses of a city with their point geometries (ADR-0003). */
public interface AddressSource {

    /**
     * Reads all addresses of the source and hands them over batch by batch, so that not all addresses need to be
     * held in memory at once. An exception of the consumer stops reading and propagates unchanged.
     *
     * @param batchConsumer receives the addresses, one batch after the other
     * @return the anomalies found in the source, e.g. features skipped for a missing value
     * @throws HeatSupplySourceException if the source cannot be read completely
     */
    List<SourceAnomaly> read(Consumer<List<ImportedAddress>> batchConsumer);
}
