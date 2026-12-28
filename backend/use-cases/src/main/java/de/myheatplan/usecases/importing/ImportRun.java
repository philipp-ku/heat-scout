package de.myheatplan.usecases.importing;

/** One import of one source, as selected by the import process (ADR-0008). */
public interface ImportRun {

    /**
     * Runs one import.
     *
     * @return the report of the run
     * @throws ImportFailedException if the run fails; the previously active data version stays active
     */
    ImportReport run();
}
