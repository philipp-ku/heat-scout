package de.myheatplan.usecases.importing;

import java.util.Optional;

/** Report of a successful import run, as logged by the import process. */
public interface ImportReport {

    /** One log line with the counts of the run; it never contains a single address (NFR-001). */
    String toLogText();

    /** Message of the failure that stopped the deletion of old data versions, if any. */
    Optional<String> cleanupFailure();
}
