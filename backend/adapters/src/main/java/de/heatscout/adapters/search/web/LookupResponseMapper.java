package de.heatscout.adapters.search.web;

import de.heatscout.domain.search.AreaLookupResult;
import de.heatscout.domain.search.LookedUpArea;
import de.heatscout.domain.shared.heatsupply.ExpectedPeriod;
import de.heatscout.domain.shared.heatsupply.HeatSupplyArea;
import de.heatscout.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;

/** Maps the domain result of a lookup to the response DTOs. */
public final class LookupResponseMapper {

    /** Returns the response for the given lookup result. */
    public HeatSupplyAreaLookupResponse toResponse(AreaLookupResult result) {
        return new HeatSupplyAreaLookupResponse(
                result.kind(),
                result.boundary(),
                result.areas().stream().map(LookupResponseMapper::toArea).toList());
    }

    private static LookedUpAreaResponse toArea(LookedUpArea lookedUp) {
        HeatSupplyArea area = lookedUp.area();
        return new LookedUpAreaResponse(
                lookedUp.relation(),
                area.city(),
                area.sourceRef().sourceId(),
                area.sourceRef().areaKey(),
                area.outlook().stream().map(LookupResponseMapper::toStatement).toList(),
                lookedUp.uncoveredYears().stream().map(Year::getValue).toList());
    }

    private static SupplyStatementResponse toStatement(SupplyStatement statement) {
        return new SupplyStatementResponse(
                statement.kind(),
                statement.referenceYear().getValue(),
                statement.category(),
                statement.qualifier().orElse(null),
                statement.expectedPeriod().map(LookupResponseMapper::toPeriod).orElse(null),
                statement.networkKind().orElse(null));
    }

    private static ExpectedPeriodResponse toPeriod(ExpectedPeriod period) {
        return new ExpectedPeriodResponse(
                period.from().map(Year::getValue).orElse(null),
                period.until().map(Year::getValue).orElse(null));
    }
}
