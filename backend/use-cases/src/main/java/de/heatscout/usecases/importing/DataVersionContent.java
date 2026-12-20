package de.heatscout.usecases.importing;

import java.util.OptionalInt;

/** What one import run stores into its data version; the steps are called by {@link DataVersionImport}. */
public interface DataVersionContent {

    /**
     * Prepares the content before a data version exists, e.g. reads a source completely; called under the source
     * lock. An {@link ImportFailedException} fails the run unchanged.
     */
    void prepare();

    /**
     * Counts the records of the active data version of the source.
     *
     * @return the number of records, or empty if the source has no active version
     */
    OptionalInt countActiveRecords();

    /**
     * Stores the content into the given data version. An {@link ImportFailedException} fails the run unchanged.
     *
     * @return the number of stored records
     */
    int store(long versionId);
}
