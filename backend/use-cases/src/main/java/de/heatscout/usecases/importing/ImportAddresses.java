package de.heatscout.usecases.importing;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Use case: imports the address index of one source (US-201, ADR-0003) with the flow of {@link DataVersionImport}.
 * The source hands the addresses over batch by batch, and every batch is stored at once into the one new data
 * version of the run, so memory stays bounded; the version is activated only after all batches are stored and the
 * run passed the empty and drop checks. No failure message contains a single address (NFR-001).
 */
public final class ImportAddresses implements ImportRun {

    private static final String RECORD_NAME = "addresses";

    private final AddressSource source;
    private final AddressStore store;
    private final SourceDescription description;
    private final DataVersionImport flow;

    /**
     * Creates the use case.
     *
     * @param source the source to read
     * @param store the store to write the data version into
     * @param description description of the source, stored with the data version
     * @param clock clock whose date in its zone becomes the import date of the data version
     * @param maxDrop largest acceptable drop in the number of addresses against the active version
     */
    public ImportAddresses(
            AddressSource source, AddressStore store, SourceDescription description, Clock clock, MaxAreaDrop maxDrop) {
        this.source = Objects.requireNonNull(source, "source must not be null");
        this.store = Objects.requireNonNull(store, "store must not be null");
        this.description = Objects.requireNonNull(description, "description must not be null");
        this.flow = new DataVersionImport(store, description, clock, maxDrop, RECORD_NAME);
    }

    /**
     * Runs one import.
     *
     * @return the summary of the run
     * @throws ImportFailedException if another import of the source is running, the source cannot be locked or
     *     read completely, returns no addresses or implausibly few addresses, or the addresses cannot be stored
     */
    @Override
    public AddressImportSummary run() {
        AddressContent content = new AddressContent();
        DataVersionOutcome outcome = flow.run(content);
        return AddressImportSummary.of(outcome, content.anomalies);
    }

    /** The addresses of one run: read and stored batch by batch in {@link #store(long)}. */
    private final class AddressContent implements DataVersionContent {

        private List<SourceAnomaly> anomalies = List.of();
        private int storedCount;

        @Override
        public void prepare() {
            // Nothing to prepare: the source is streamed into the data version in store(long).
        }

        @Override
        public OptionalInt countActiveRecords() {
            return store.countActiveAddresses(description.dataSetKey()); // STUB #119
        }

        @Override
        public int store(long versionId) {
            anomalies = source.read(batch -> storeBatch(versionId, batch));
            return storedCount;
        }

        private void storeBatch(long versionId, List<ImportedAddress> batch) {
            store.storeAddresses(versionId, batch);
            storedCount += batch.size();
        }
    }
}
