package de.myheatplan.usecases.importing;

import java.util.Optional;

/**
 * Port to the data versions of a store. Every import run writes into its own data version, which is only served
 * after it has been activated (ADR-0008).
 */
public interface DataVersionStore {

    /**
     * Tries to lock the given data set for one import run.
     *
     * @return the lock, or empty if another import of the data set holds it
     */
    Optional<SourceLock> tryLock(DataSetKey dataSetKey);

    /**
     * Creates a new data version in status IMPORTING with the given metadata of its data set and returns its id.
     */
    long beginVersion(DataVersionMetadata metadata);

    /** Makes the given data version the active one of its data set and supersedes the previous one. */
    void activate(long versionId);

    /** Marks the given data version as failed. */
    void markFailed(long versionId);

    /**
     * Deletes the old data versions of the given data set with their content: all versions in status IMPORTING,
     * which the lock of the data set reveals as orphans of crashed runs, and all versions in status SUPERSEDED and
     * FAILED except the newest of each status. The active version and the versions of other data sets, also of the
     * same source, are never deleted; all or nothing.
     *
     * @return the number of deleted data versions
     */
    int deleteOldVersions(DataSetKey dataSetKey);
}
