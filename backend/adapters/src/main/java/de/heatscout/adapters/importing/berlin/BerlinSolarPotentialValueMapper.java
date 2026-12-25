package de.heatscout.adapters.importing.berlin;

import de.heatscout.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.heatscout.adapters.importing.wfs.WfsFeature;

/** STUB for #146: maps the values of a building of the Berlin solar layer to a solar potential (R-039). */
public final class BerlinSolarPotentialValueMapper {

    /**
     * Reads the solar potential of the given building with one anomaly for each unusable attribute, in the order area,
     * modules, power, monument, link.
     */
    public FactReading toSolarPotential(WfsFeature feature) {
        throw new UnsupportedOperationException("stub for #146");
    }
}
