package de.heatscout.usecases.importing;

import java.util.Optional;

/**
 * Port to the data versions of a store. Every import run writes into its own data version, which is only served
 * after it has been activated (ADR-0008).
 */
public interface DataVersionStore {

    /**
     * Tries to lock the given source for one import run.
     *
     * @return the lock, or empty if another import of the source holds it
     */
    Optional<SourceLock> tryLock(DataSetKey dataSetKey); // STUB #119

    /**
     * Creates a new data version in status IMPORTING with the given metadata of its source and returns its id.
     */
    long beginVersion(DataVersionMetadata metadata);

    /** Makes the given data version the active one of its source and supersedes the previous one. */
    void activate(long versionId);

    /** Marks the given data version as failed. */
    void markFailed(long versionId);

    /**
     * Deletes the old data versions of the given source with their content: all versions in status IMPORTING,
     * which the source lock reveals as orphans of crashed runs, and all versions in status SUPERSEDED and FAILED
     * except the newest of each status. The active version and the versions of other sources are never deleted;
     * all or nothing.
     *
     * @return the number of deleted data versions
     */
    int deleteOldVersions(DataSetKey dataSetKey); // STUB #119
}
