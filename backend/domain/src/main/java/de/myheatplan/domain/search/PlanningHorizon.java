package de.myheatplan.domain.search;

import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Planning horizon of the heat plans: 2025 to 2045 in steps of five years (#72, decision 2). Years of the horizon
 * without any statement of an area are not covered; nothing is derived for them (ADR-0004).
 */
public final class PlanningHorizon {

    private static final List<Year> YEARS =
            List.of(Year.of(2025), Year.of(2030), Year.of(2035), Year.of(2040), Year.of(2045));

    private PlanningHorizon() {}

    /** Returns the years of the horizon, in ascending order, for which the area has no statement. */
    public static List<Year> uncoveredYears(HeatSupplyArea area) {
        Set<Year> covered =
                area.outlook().stream().map(SupplyStatement::referenceYear).collect(Collectors.toSet());
        return YEARS.stream().filter(year -> !covered.contains(year)).toList();
    }
}
