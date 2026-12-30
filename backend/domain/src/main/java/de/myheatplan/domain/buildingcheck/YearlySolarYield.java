package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import java.util.List;
import java.util.Optional;

/** TDD stub (#193). */
public record YearlySolarYield(long fromKilowattHours, long toKilowattHours) {

    public static Optional<YearlySolarYield> of(double peakPowerKilowatts, List<RoofSide> sides) {
        throw new UnsupportedOperationException("TDD stub (#193)");
    }
}
