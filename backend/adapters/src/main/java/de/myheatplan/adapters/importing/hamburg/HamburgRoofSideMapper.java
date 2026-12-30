package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.util.List;
import java.util.Optional;

/** TDD stub (#192): maps nothing. */
public final class HamburgRoofSideMapper {

    /** TDD stub (#192). */
    public RoofSideReading toRoofSide(WfsFeature feature) {
        throw new UnsupportedOperationException("TDD stub (#192)");
    }

    /** The side, or the reasons why it is unusable; both are empty for a side that is not suitable. */
    public record RoofSideReading(Optional<RoofSide> side, List<SourceAnomaly> anomalies) {}
}
