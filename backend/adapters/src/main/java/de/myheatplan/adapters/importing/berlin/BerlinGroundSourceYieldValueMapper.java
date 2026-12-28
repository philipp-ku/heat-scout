package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.domain.shared.buildingcheck.GroundSourceYieldClass;
import java.util.Map;
import java.util.Optional;

/**
 * Maps the values of the Berlin ground-source yield layer ({@code entzug}, in W/m) to the domain model (R-040). The
 * complete text is compared exactly.
 */
public final class BerlinGroundSourceYieldValueMapper {

    private static final String WATER = "Gewässer";

    private static final Map<String, GroundSourceYieldClass> YIELD_CLASSES = Map.of(
            "≤ 25",
            GroundSourceYieldClass.UP_TO_25,
            "> 25 - 30",
            GroundSourceYieldClass.FROM_25_TO_30,
            "> 30 - 35",
            GroundSourceYieldClass.FROM_30_TO_35,
            "> 35 - 40",
            GroundSourceYieldClass.FROM_35_TO_40,
            "> 40 - 45",
            GroundSourceYieldClass.FROM_40_TO_45,
            "> 45",
            GroundSourceYieldClass.ABOVE_45);

    /** Returns the yield class of an {@code entzug} value; empty for water and if the value is not listed. */
    public Optional<GroundSourceYieldClass> toYieldClass(String sourceValue) {
        return Optional.ofNullable(YIELD_CLASSES.get(sourceValue));
    }

    /** Returns whether the {@code entzug} value stands for water, the only listed value without a yield class. */
    boolean isWater(String sourceValue) {
        return WATER.equals(sourceValue);
    }
}
