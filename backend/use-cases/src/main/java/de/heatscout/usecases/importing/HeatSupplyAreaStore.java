package de.heatscout.usecases.importing;

import java.util.List;

/**
 * Port to the storage of imported heat supply areas. Every import run writes into its own data
 * version, which is only served after it has been activated (ADR-0008).
 */
public interface HeatSupplyAreaStore {

    /**
     * Creates a new data version in status IMPORTING with the given metadata of its source and returns
     * its id.
     */
    long beginVersion(DataVersionMetadata metadata);

    /** Stores all areas with their statements in the given data version; all or nothing. */
    void storeAreas(long versionId, List<ImportedArea> areas);

    /** Makes the given data version the active one of its source and supersedes the previous one. */
    void activate(long versionId);

    /** Marks the given data version as failed. */
    void markFailed(long versionId);
}
