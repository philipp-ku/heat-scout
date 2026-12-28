package de.myheatplan.usecases.importing;

import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import java.time.Clock;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Use case: reads all building check areas of one source and stores them as a new data version, which is activated
 * only after everything has been stored (ADR-0008, ADR-0015). A run that reads implausibly few areas, counted over
 * all kinds, compared to the active version is stored as a failed version and not activated (#59). After an
 * activation the old data versions of the data set are deleted (#58). The flow is the one of {@link
 * DataVersionImport}. The source hands the areas over batch by batch, and every batch is stored at once into the one new
 * data version of the run, so memory stays bounded.
 */
public final class ImportBuildingCheck implements ImportRun {

    private static final String RECORD_NAME = "areas";

    private final BuildingCheckSource source;
    private final BuildingCheckStore store;
    private final SourceDescription description;
    private final DataVersionImport flow;

    /**
     * Creates the use case.
     *
     * @param source the source to read
     * @param store the store to write the data version into
     * @param description description of the data set, stored with the data version
     * @param clock clock whose date in its zone becomes the import date of the data version
     * @param maxAreaDrop largest acceptable drop in the number of areas against the active version
     */
    public ImportBuildingCheck(
            BuildingCheckSource source,
            BuildingCheckStore store,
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
     * @throws ImportFailedException if another import of the data set is running, the data set cannot be locked
     *     or read completely, returns no areas or implausibly few areas, or the areas cannot be stored
     */
    @Override
    public BuildingCheckImportSummary run() {
        AreaContent content = new AreaContent();
        DataVersionOutcome outcome = flow.run(content);
        return BuildingCheckImportSummary.of(
                outcome, content.areaCounts, content.missingValueCounts, content.anomalies);
    }

    /** The areas of one run: read, stored and counted batch by batch in {@link #store(long)}. */
    private final class AreaContent implements DataVersionContent {

        private final Map<BuildingCheckKind, Integer> areaCounts = new EnumMap<>(BuildingCheckKind.class);
        private final Map<BuildingCheckKind, Integer> missingValueCounts = new EnumMap<>(BuildingCheckKind.class);
        private List<SourceAnomaly> anomalies = List.of();
        private int storedCount;

        @Override
        public void prepare() {
            // Nothing to prepare: the source is streamed into the data version in store(long).
        }

        @Override
        public OptionalInt countActiveRecords() {
            return store.countActiveAreas(description.dataSetKey());
        }

        @Override
        public int store(long versionId) {
            anomalies = source.read(batch -> storeBatch(versionId, batch));
            return storedCount;
        }

        private void storeBatch(long versionId, List<ImportedBuildingCheckArea> batch) {
            store.storeAreas(versionId, batch);
            storedCount += batch.size();
            batch.forEach(imported -> count(imported.area().fact()));
        }

        private void count(BuildingCheckFact fact) {
            areaCounts.merge(fact.kind(), 1, Integer::sum);
            missingValueCounts.merge(fact.kind(), fact.hasValue() ? 0 : 1, Integer::sum);
        }
    }
}
