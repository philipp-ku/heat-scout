package de.heatscout.usecases.importing;

import java.util.List;
import java.util.OptionalInt;

/**
 * Port to the storage of the address index. Every import run writes all its batches into its own data version,
 * which is only served after it has been activated (ADR-0003, ADR-0008).
 */
public interface AddressStore extends DataVersionStore {

    /** Stores one batch of addresses in the given data version; all or nothing per batch. */
    void storeAddresses(long versionId, List<ImportedAddress> batch);

    /**
     * Counts the addresses of the active data version of the given source.
     *
     * @return the number of addresses, or empty if the source has no active version
     */
    OptionalInt countActiveAddresses(DataSetKey dataSetKey); // STUB #119
}
