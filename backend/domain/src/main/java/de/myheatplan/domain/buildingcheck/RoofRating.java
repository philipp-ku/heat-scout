package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.heatsupply.City;
import java.util.Optional;

/** TDD stub (#193). */
public enum RoofRating {
    VERY_GOOD,
    GOOD,
    LESS_GOOD;

    public static Optional<RoofRating> of(double yieldKilowattHoursPerKilowatt, City city) {
        throw new UnsupportedOperationException("TDD stub (#193)");
    }
}
