package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/** Building check facts that exist for a city (ADR-0015, decision 3). */
public final class CityFacts {

    private CityFacts() {}

    /** Returns the kinds of facts of the given city, always in the order of {@link BuildingCheckKind}. */
    public static Set<BuildingCheckKind> kindsOf(City city) {
        Objects.requireNonNull(city, "city must not be null");
        return Collections.unmodifiableSet(
                switch (city) {
                    case HAMBURG ->
                        EnumSet.of(
                                BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE,
                                BuildingCheckKind.HEAT_PUMP_AIR_SOURCE,
                                BuildingCheckKind.HEATING_MIX,
                                BuildingCheckKind.SOLAR_POTENTIAL);
                    case BERLIN ->
                        EnumSet.of(
                                BuildingCheckKind.BUILDING_TYPE,
                                BuildingCheckKind.BUILDING_AGE,
                                BuildingCheckKind.GEOTHERMAL_PERMISSION,
                                BuildingCheckKind.SOLAR_POTENTIAL,
                                BuildingCheckKind.GROUND_SOURCE_YIELD);
                });
    }
}
