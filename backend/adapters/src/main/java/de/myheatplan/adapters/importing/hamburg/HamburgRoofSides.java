package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.util.List;

/** TDD stub (#192): only the layer and its properties are final. */
public final class HamburgRoofSides {

    /** Layer of the roof sides. */
    public static final String TYPE_NAME = "de.hh.up:dachseiten";

    /** Properties requested from the layer. */
    public static final List<String> PROPERTY_NAMES = List.of(
            "de.hh.up:buildingid",
            "de.hh.up:eignung",
            "de.hh.up:power",
            "de.hh.up:aspect",
            "de.hh.up:slope",
            "de.hh.up:aufstd",
            "de.hh.up:ertkwp_k",
            "de.hh.up:ertkwp_ka");

    /** TDD stub (#192): ignores its arguments. */
    public HamburgRoofSides(HamburgWfsClient client, WfsFeatureParser parser, HamburgRoofSideMapper mapper) {}

    /** TDD stub (#192). */
    public RoofSidesByBuilding read() {
        throw new UnsupportedOperationException("TDD stub (#192)");
    }

    /** TDD stub (#192): cannot be created yet. */
    public static final class RoofSidesByBuilding {

        private RoofSidesByBuilding() {}

        /** TDD stub (#192). */
        public List<RoofSide> of(String buildingId) {
            throw new UnsupportedOperationException("TDD stub (#192)");
        }

        /** TDD stub (#192). */
        public List<SourceAnomaly> anomalies() {
            throw new UnsupportedOperationException("TDD stub (#192)");
        }
    }
}
