package de.heatscout.usecases.importing;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Use case: reads all heat supply areas of one source and stores them as a new data version, which is
 * activated only after everything has been stored (ADR-0008). A run that reads implausibly few areas
 * compared to the active version is stored as a failed version and not activated (#59). After an activation
 * the old data versions of the source are deleted (#58); failed versions of repeatedly rejected runs therefore
 * stay until the next activation of the source.
 */
public final class ImportHeatSupplyAreas {

    private final HeatSupplyAreaSource source;
    private final HeatSupplyAreaStore store;
    private final SourceDescription description;
    private final Clock clock;
    private final MaxAreaDrop maxAreaDrop;

    /**
     * Creates the use case.
     *
     * @param source the source to read
     * @param store the store to write the data version into
     * @param description description of the source, stored with the data version
     * @param clock clock whose date in its zone becomes the import date of the data version
     * @param maxAreaDrop largest acceptable drop in the number of areas against the active version
     */
    public ImportHeatSupplyAreas(
            HeatSupplyAreaSource source,
            HeatSupplyAreaStore store,
            SourceDescription description,
            Clock clock,
            MaxAreaDrop maxAreaDrop) {
        this.source = Objects.requireNonNull(source, "source must not be null");
        this.store = Objects.requireNonNull(store, "store must not be null");
        this.description = Objects.requireNonNull(description, "description must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.maxAreaDrop = Objects.requireNonNull(maxAreaDrop, "maxAreaDrop must not be null");
    }

    /**
     * Runs one import.
     *
     * @return the summary of the run
     * @throws ImportFailedException if another import of the source is running, the source cannot be
     *     locked or read, returns no areas or implausibly few areas, or the areas cannot be stored
     */
    public ImportSummary run() {
        try (SourceLock lock = lockSource()) {
            return importLocked();
        }
    }

    private SourceLock lockSource() {
        return tryLock()
                .orElseThrow(() -> new ImportFailedException(
                        "Cannot import source " + description.sourceId() + ": another import of it is running"));
    }

    private Optional<SourceLock> tryLock() {
        try {
            return store.tryLock(description.sourceId());
        } catch (RuntimeException e) {
            throw new ImportFailedException("Locking source " + description.sourceId() + " failed", e);
        }
    }

    private ImportSummary importLocked() {
        SourceReadResult result = readSource();
        requireAreas(result);
        OptionalInt activeAreaCount = countActiveAreas();
        long versionId = beginVersion();
        storeAndActivate(versionId, result, activeAreaCount);
        return deleteOldVersions(versionId, result);
    }

    private SourceReadResult readSource() {
        try {
            return source.read();
        } catch (RuntimeException e) {
            throw new ImportFailedException("Reading source " + description.sourceId() + " failed", e);
        }
    }

    /** An empty result would replace the active version with nothing, so it is rejected (#25). */
    private void requireAreas(SourceReadResult result) {
        if (result.areas().isEmpty()) {
            throw new ImportFailedException("Source " + description.sourceId() + " returned no areas");
        }
    }

    private OptionalInt countActiveAreas() {
        try {
            return store.countActiveAreas(description.sourceId());
        } catch (RuntimeException e) {
            throw new ImportFailedException(
                    "Counting the active areas of source " + description.sourceId() + " failed", e);
        }
    }

    private long beginVersion() {
        try {
            return store.beginVersion(metadata());
        } catch (RuntimeException e) {
            throw new ImportFailedException(
                    "Creating a data version of source " + description.sourceId() + " failed", e);
        }
    }

    private DataVersionMetadata metadata() {
        return new DataVersionMetadata(description, new DataDate(LocalDate.now(clock), DataDateKind.IMPORT_DATE));
    }

    private void storeAndActivate(long versionId, SourceReadResult result, OptionalInt activeAreaCount) {
        try {
            store.storeAreas(versionId, result.areas());
        } catch (RuntimeException e) {
            throw storingFailed(versionId, e);
        }
        rejectImplausibleDrop(versionId, result.areas().size(), activeAreaCount);
        try {
            store.activate(versionId);
        } catch (RuntimeException e) {
            throw storingFailed(versionId, e);
        }
    }

    private ImportFailedException storingFailed(long versionId, RuntimeException failure) {
        markFailed(versionId, failure);
        return new ImportFailedException(
                "Storing data version " + versionId + " of source " + description.sourceId() + " failed", failure);
    }

    /**
     * The rejected version keeps its stored areas for diagnosis (#59); without an active version, i.e. on the
     * first import, there is nothing to compare with.
     */
    private void rejectImplausibleDrop(long versionId, int newCount, OptionalInt activeAreaCount) {
        if (activeAreaCount.isEmpty() || !maxAreaDrop.isImplausible(activeAreaCount.getAsInt(), newCount)) {
            return;
        }
        ImportFailedException failure = new ImportFailedException("Source " + description.sourceId() + " returned "
                + newCount + " areas, fewer than " + maxAreaDrop.minimumSharePercent() + " % of the "
                + activeAreaCount.getAsInt() + " areas of the active version");
        markFailed(versionId, failure);
        throw failure;
    }

    /**
     * The new version is already active, so a failing cleanup does not fail the run; it is reported in the
     * summary and the next run tries again.
     */
    private ImportSummary deleteOldVersions(long versionId, SourceReadResult result) {
        try {
            int deletedVersionCount = store.deleteOldVersions(description.sourceId());
            return ImportSummary.of(versionId, result, deletedVersionCount, Optional.empty());
        } catch (RuntimeException e) {
            return ImportSummary.of(
                    versionId, result, 0, Optional.of(Objects.requireNonNullElse(e.getMessage(), e.toString())));
        }
    }

    private void markFailed(long versionId, RuntimeException failure) {
        try {
            store.markFailed(versionId);
        } catch (RuntimeException e) {
            failure.addSuppressed(e);
        }
    }
}
