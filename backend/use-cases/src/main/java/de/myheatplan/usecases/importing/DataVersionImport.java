package de.myheatplan.usecases.importing;

import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The data version flow shared by all imports (ADR-0008): locks the data set, prepares the content, counts the
 * records of the active version, begins a new version, stores the content into it and activates it only if it holds
 * records and not implausibly fewer than the active version (#25, #59). After an activation the old data versions
 * of the data set are deleted (#58); a failing cleanup does not fail the run. A failed run marks its version as
 * failed and keeps the previously active version.
 */
public final class DataVersionImport {

    private final DataVersionStore store;
    private final SourceDescription description;
    private final Clock clock;
    private final MaxAreaDrop maxDrop;
    private final String recordName;

    /**
     * Creates the flow.
     *
     * @param store the store to write the data version into
     * @param description description of the data set, stored with the data version
     * @param clock clock whose date in its zone becomes the import date of the data version
     * @param maxDrop largest acceptable drop in the number of records against the active version
     * @param recordName plural name of the records in failure messages, e.g. {@code areas}
     */
    public DataVersionImport(
            DataVersionStore store,
            SourceDescription description,
            Clock clock,
            MaxAreaDrop maxDrop,
            String recordName) {
        this.store = Objects.requireNonNull(store, "store must not be null");
        this.description = Objects.requireNonNull(description, "description must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.maxDrop = Objects.requireNonNull(maxDrop, "maxDrop must not be null");
        this.recordName = Objects.requireNonNull(recordName, "recordName must not be null");
    }

    /**
     * Runs the flow for the given content.
     *
     * @return the outcome of the run
     * @throws ImportFailedException if another import of the data set is running, the data set cannot be locked, the
     *     content cannot be prepared or stored, holds no records or implausibly few records, or the version cannot
     *     be activated
     */
    public DataVersionOutcome run(DataVersionContent content) {
        try (SourceLock lock = lockDataSet()) {
            return runLocked(content);
        }
    }

    private SourceLock lockDataSet() {
        return tryLock()
                .orElseThrow(() -> new ImportFailedException(
                        "Cannot import source " + dataSetKey() + ": another import of it is running"));
    }

    private Optional<SourceLock> tryLock() {
        try {
            return store.tryLock(dataSetKey());
        } catch (RuntimeException e) {
            throw new ImportFailedException("Locking source " + dataSetKey() + " failed", e);
        }
    }

    private DataVersionOutcome runLocked(DataVersionContent content) {
        prepare(content);
        OptionalInt activeCount = countActiveRecords(content);
        long versionId = beginVersion();
        int recordCount = storeAndActivate(versionId, content, activeCount);
        return deleteOldVersions(versionId, recordCount);
    }

    private void prepare(DataVersionContent content) {
        try {
            content.prepare();
        } catch (ImportFailedException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ImportFailedException("Preparing the import of source " + dataSetKey() + " failed", e);
        }
    }

    private OptionalInt countActiveRecords(DataVersionContent content) {
        try {
            return content.countActiveRecords();
        } catch (RuntimeException e) {
            throw new ImportFailedException(
                    "Counting the active " + recordName + " of source " + dataSetKey() + " failed", e);
        }
    }

    private long beginVersion() {
        try {
            return store.beginVersion(metadata());
        } catch (RuntimeException e) {
            throw new ImportFailedException("Creating a data version of source " + dataSetKey() + " failed", e);
        }
    }

    private DataVersionMetadata metadata() {
        return new DataVersionMetadata(description, new DataDate(LocalDate.now(clock), DataDateKind.IMPORT_DATE));
    }

    private int storeAndActivate(long versionId, DataVersionContent content, OptionalInt activeCount) {
        int recordCount = store(versionId, content);
        requireRecords(versionId, recordCount);
        rejectImplausibleDrop(versionId, recordCount, activeCount);
        try {
            store.activate(versionId);
        } catch (RuntimeException e) {
            throw storingFailed(versionId, e);
        }
        return recordCount;
    }

    private int store(long versionId, DataVersionContent content) {
        try {
            return content.store(versionId);
        } catch (ImportFailedException e) {
            markFailed(versionId, e);
            throw e;
        } catch (RuntimeException e) {
            throw storingFailed(versionId, e);
        }
    }

    private ImportFailedException storingFailed(long versionId, RuntimeException failure) {
        markFailed(versionId, failure);
        return new ImportFailedException(
                "Storing data version " + versionId + " of source " + dataSetKey() + " failed", failure);
    }

    /** An empty run would replace the active version with nothing, so it is rejected (#25). */
    private void requireRecords(long versionId, int recordCount) {
        if (recordCount == 0) {
            reject(versionId, new ImportFailedException("Source " + dataSetKey() + " returned no " + recordName));
        }
    }

    /**
     * The rejected version keeps its stored records for diagnosis (#59); without an active version, i.e. on the
     * first import, there is nothing to compare with.
     */
    private void rejectImplausibleDrop(long versionId, int newCount, OptionalInt activeCount) {
        if (activeCount.isEmpty() || !maxDrop.isImplausible(activeCount.getAsInt(), newCount)) {
            return;
        }
        reject(
                versionId,
                new ImportFailedException("Source " + dataSetKey() + " returned " + newCount + " " + recordName
                        + ", fewer than " + maxDrop.minimumSharePercent() + " % of the " + activeCount.getAsInt()
                        + " " + recordName + " of the active version"));
    }

    private void reject(long versionId, ImportFailedException failure) {
        markFailed(versionId, failure);
        throw failure;
    }

    /**
     * The new version is already active, so a failing cleanup does not fail the run; it is reported in the outcome
     * and the next run tries again.
     */
    private DataVersionOutcome deleteOldVersions(long versionId, int recordCount) {
        try {
            int deletedVersionCount = store.deleteOldVersions(dataSetKey());
            return new DataVersionOutcome(versionId, recordCount, deletedVersionCount, Optional.empty());
        } catch (RuntimeException e) {
            return new DataVersionOutcome(
                    versionId, recordCount, 0, Optional.of(Objects.requireNonNullElse(e.getMessage(), e.toString())));
        }
    }

    private void markFailed(long versionId, RuntimeException failure) {
        try {
            store.markFailed(versionId);
        } catch (RuntimeException e) {
            failure.addSuppressed(e);
        }
    }

    private DataSetKey dataSetKey() {
        return description.dataSetKey();
    }
}
