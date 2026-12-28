package de.myheatplan.domain.search;

import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Categories of an area by statement kind and reference year. Two areas have a different category if their profiles
 * differ; qualifier, expected period and network kind are not part of the profile (#72, decision 1a).
 */
public final class CategoryProfile {

    private final Map<StatementSlot, HeatSupplyCategory> categories;

    private CategoryProfile(Map<StatementSlot, HeatSupplyCategory> categories) {
        this.categories = categories;
    }

    /** Returns the category profile of the outlook of the given area. */
    public static CategoryProfile of(HeatSupplyArea area) {
        return new CategoryProfile(area.outlook().stream()
                .collect(Collectors.toUnmodifiableMap(StatementSlot::of, SupplyStatement::category)));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CategoryProfile profile && categories.equals(profile.categories);
    }

    @Override
    public int hashCode() {
        return categories.hashCode();
    }

    private record StatementSlot(StatementKind kind, Year referenceYear) {

        private static StatementSlot of(SupplyStatement statement) {
            return new StatementSlot(statement.kind(), statement.referenceYear());
        }
    }
}
