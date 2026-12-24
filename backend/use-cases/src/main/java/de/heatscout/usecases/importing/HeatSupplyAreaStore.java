package de.heatscout.usecases.importing;

import java.util.List;
import java.util.OptionalInt;

/**
 * Port to the storage of imported heat supply areas. Every import run writes into its own data version, which is
 * only served after it has been activated (ADR-0008).
 */
public interface HeatSupplyAreaStore extends DataVersionStore {

    /**
     * Counts the areas of the active data version of the given source.
     *
     * @return the number of areas, or empty if the source has no active version
     */
    OptionalInt countActiveAreas(DataSetKey dataSetKey); // STUB #119

    /** Stores all areas with their statements in the given data version; all or nothing. */
    void storeAreas(long versionId, List<ImportedArea> areas);
}
