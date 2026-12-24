package de.heatscout.usecases.importing;

import java.util.List;
import java.util.OptionalInt;

/**
 * Port to the storage of imported building check areas. Every import run writes into its own data version, which
 * is only served after it has been activated (ADR-0008, ADR-0015).
 */
public interface BuildingCheckStore extends DataVersionStore {

    /**
     * Counts the areas of all kinds of the active data version of the given data set.
     *
     * @return the number of areas, or empty if the data set has no active version
     */
    OptionalInt countActiveAreas(DataSetKey dataSetKey);

    /** Stores all areas with their facts in the given data version; all or nothing. */
    void storeAreas(long versionId, List<ImportedBuildingCheckArea> areas);
}
