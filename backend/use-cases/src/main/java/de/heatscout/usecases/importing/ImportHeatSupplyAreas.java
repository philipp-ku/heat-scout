package de.heatscout.usecases.importing;

import java.util.Objects;

/**
 * Use case: reads all heat supply areas of one source and stores them as a new data version, which is
 * activated only after everything has been stored (ADR-0008).
 */
public final class ImportHeatSupplyAreas {

    private final HeatSupplyAreaSource source;
    private final HeatSupplyAreaStore store;
    private final String sourceId;

    public ImportHeatSupplyAreas(HeatSupplyAreaSource source, HeatSupplyAreaStore store, String sourceId) {
        this.source = Objects.requireNonNull(source, "source must not be null");
        this.store = Objects.requireNonNull(store, "store must not be null");
        this.sourceId = Objects.requireNonNull(sourceId, "sourceId must not be null");
        if (sourceId.isBlank()) {
            throw new IllegalArgumentException("sourceId must not be blank but was '" + sourceId + "'");
        }
    }

    /**
     * Runs one import.
     *
     * @return the summary of the run
     * @throws ImportFailedException if the source cannot be read, returns no areas or the areas cannot
     *     be stored
     */
    public ImportSummary run() {
        SourceReadResult result = readSource();
        requireAreas(result);
        long versionId = beginVersion();
        storeAndActivate(versionId, result);
        return ImportSummary.of(versionId, result);
    }

    private SourceReadResult readSource() {
        try {
            return source.read();
        } catch (RuntimeException e) {
            throw new ImportFailedException("Reading source " + sourceId + " failed", e);
        }
    }

    /** An empty result would replace the active version with nothing, so it is rejected (#25). */
    private void requireAreas(SourceReadResult result) {
        if (result.areas().isEmpty()) {
            throw new ImportFailedException("Source " + sourceId + " returned no areas");
        }
    }

    private long beginVersion() {
        try {
            return store.beginVersion(sourceId);
        } catch (RuntimeException e) {
            throw new ImportFailedException("Creating a data version of source " + sourceId + " failed", e);
        }
    }

    private void storeAndActivate(long versionId, SourceReadResult result) {
        try {
            store.storeAreas(versionId, result.areas());
            store.activate(versionId);
        } catch (RuntimeException e) {
            markFailed(versionId, e);
            throw new ImportFailedException(
                    "Storing data version " + versionId + " of source " + sourceId + " failed", e);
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
