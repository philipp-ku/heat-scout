package de.myheatplan.domain.search;

import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import java.time.Year;
import java.util.List;
import java.util.Objects;

/**
 * Area of a lookup result.
 *
 * @param area the area with its full outlook
 * @param relation relation of the area to the location
 * @param uncoveredYears years of the planning horizon without a statement of the area
 */
public record LookedUpArea(HeatSupplyArea area, AreaRelation relation, List<Year> uncoveredYears) {

    public LookedUpArea {
        Objects.requireNonNull(area, "area must not be null");
        Objects.requireNonNull(relation, "relation must not be null");
        uncoveredYears = List.copyOf(uncoveredYears);
    }
}
