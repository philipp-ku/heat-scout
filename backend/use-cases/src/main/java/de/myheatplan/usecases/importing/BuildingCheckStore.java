package de.myheatplan.usecases.importing;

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

    /** Stores one batch of areas with their facts in the given data version; all or nothing per batch. */
    void storeAreas(long versionId, List<ImportedBuildingCheckArea> areas);
}
