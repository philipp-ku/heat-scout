package de.heatscout.usecases.importing;

import java.time.Clock;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Use case: reads all heat supply areas of one source and stores them as a new data version, which is activated
 * only after everything has been stored (ADR-0008). A run that reads implausibly few areas compared to the active
 * version is stored as a failed version and not activated (#59). After an activation the old data versions of the
 * source are deleted (#58); failed versions of repeatedly rejected runs therefore stay until the next activation of
 * the source. The flow is the one of {@link DataVersionImport}; the source is read completely before a data version
 * is created.
 */
public final class ImportHeatSupplyAreas implements ImportRun {

    private static final String RECORD_NAME = "areas";

    private final HeatSupplyAreaSource source;
    private final HeatSupplyAreaStore store;
    private final SourceDescription description;
    private final DataVersionImport flow;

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
        this.flow = new DataVersionImport(store, description, clock, maxAreaDrop, RECORD_NAME);
    }

    /**
     * Runs one import.
     *
     * @return the summary of the run
     * @throws ImportFailedException if another import of the source is running, the source cannot be locked or
     *     read, returns no areas or implausibly few areas, or the areas cannot be stored
     */
    @Override
    public ImportSummary run() {
        AreaContent content = new AreaContent();
        DataVersionOutcome outcome = flow.run(content);
        return ImportSummary.of(
                outcome.versionId(), content.result, outcome.deletedVersionCount(), outcome.cleanupFailure());
    }

    /** The areas of one run: read completely in {@link #prepare()}, stored in one call. */
    private final class AreaContent implements DataVersionContent {

        private SourceReadResult result;

        @Override
        public void prepare() {
            result = readSource();
            if (result.areas().isEmpty()) {
                throw new ImportFailedException("Source " + description.sourceId() + " returned no " + RECORD_NAME);
            }
        }

        @Override
        public OptionalInt countActiveRecords() {
            return store.countActiveAreas(description.dataSetKey()); // STUB #119
        }

        @Override
        public int store(long versionId) {
            store.storeAreas(versionId, result.areas());
            return result.areas().size();
        }

        private SourceReadResult readSource() {
            try {
                return source.read();
            } catch (RuntimeException e) {
                throw new ImportFailedException("Reading source " + description.sourceId() + " failed", e);
            }
        }
    }
}
