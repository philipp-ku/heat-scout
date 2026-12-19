package de.heatscout.usecases.importing;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Port to the storage of imported heat supply areas. Every import run writes into its own data
 * version, which is only served after it has been activated (ADR-0008).
 */
public interface HeatSupplyAreaStore {

    /**
     * Tries to lock the given source for one import run.
     *
     * @return the lock, or empty if another import of the source holds it
     */
    Optional<SourceLock> tryLock(String sourceId);

    /**
     * Counts the areas of the active data version of the given source.
     *
     * @return the number of areas, or empty if the source has no active version
     */
    OptionalInt countActiveAreas(String sourceId);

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

    /**
     * Deletes the old data versions of the given source with their areas and statements: all versions in
     * status IMPORTING, which the source lock reveals as orphans of crashed runs, and all versions in status
     * SUPERSEDED and FAILED except the newest of each status. The active version and the versions of other
     * sources are never deleted; all or nothing.
     *
     * @return the number of deleted data versions
     */
    int deleteOldVersions(String sourceId);
}
