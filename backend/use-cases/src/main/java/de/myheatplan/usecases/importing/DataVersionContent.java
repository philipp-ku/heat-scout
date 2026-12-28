package de.myheatplan.usecases.importing;

import java.util.OptionalInt;

/** What one import run stores into its data version; the steps are called by {@link DataVersionImport}. */
public interface DataVersionContent {

    /**
     * Prepares the content before a data version exists, e.g. reads a source completely; called under the
     * lock of the data set. An {@link ImportFailedException} fails the run unchanged.
     */
    void prepare();

    /**
     * Counts the records of the active data version of the data set.
     *
     * @return the number of records, or empty if the data set has no active version
     */
    OptionalInt countActiveRecords();

    /**
     * Stores the content into the given data version. An {@link ImportFailedException} fails the run unchanged.
     *
     * @return the number of stored records
     */
    int store(long versionId);
}
