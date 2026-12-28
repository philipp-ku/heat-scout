package de.myheatplan.usecases.importing;

import java.util.Optional;

/**
 * Outcome of a successful run of the data version flow of {@link DataVersionImport}.
 *
 * @param versionId id of the stored and activated data version
 * @param recordCount number of stored records
 * @param deletedVersionCount number of old data versions of the data set deleted after the activation
 * @param cleanupFailure message of the failure that stopped the deletion of old data versions, if any
 */
public record DataVersionOutcome(
        long versionId, int recordCount, int deletedVersionCount, Optional<String> cleanupFailure) {}
