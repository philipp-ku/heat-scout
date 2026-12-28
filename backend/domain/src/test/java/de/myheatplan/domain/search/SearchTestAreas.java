package de.myheatplan.domain.search;

import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.List;
import java.util.Optional;

/**
 * Test support: heat supply areas in the shape the imports produce them (Berlin: five statements, 2025 {@code
 * STATUS_QUO} and 2030–2045 {@code BASE_YEAR}; Hamburg: one {@code TARGET} statement for 2040). Not production
 * code.
 */
final class SearchTestAreas {

    static final String BERLIN_SOURCE = "DS-BER-01";
    static final String HAMBURG_SOURCE = "DS-HH-04";

    private SearchTestAreas() {}

    /** A Berlin area with the same category in all five years. */
    static HeatSupplyArea berlin(String areaKey, HeatSupplyCategory category) {
        return berlin(areaKey, category, category, category, category, category);
    }

    /** A Berlin area with one category per year 2025, 2030, 2035, 2040 and 2045. */
    static HeatSupplyArea berlin(
            String areaKey,
            HeatSupplyCategory in2025,
            HeatSupplyCategory in2030,
            HeatSupplyCategory in2035,
            HeatSupplyCategory in2040,
            HeatSupplyCategory in2045) {
        return new HeatSupplyArea(
                City.BERLIN,
                new SourceReference(BERLIN_SOURCE, areaKey),
                List.of(
                        statement(StatementKind.STATUS_QUO, 2025, in2025),
                        statement(StatementKind.BASE_YEAR, 2030, in2030),
                        statement(StatementKind.BASE_YEAR, 2035, in2035),
                        statement(StatementKind.BASE_YEAR, 2040, in2040),
                        statement(StatementKind.BASE_YEAR, 2045, in2045)));
    }

    /** A Hamburg area with its one target statement for 2040. */
    static HeatSupplyArea hamburg(String areaKey, HeatSupplyCategory category) {
        return new HeatSupplyArea(
                City.HAMBURG,
                new SourceReference(HAMBURG_SOURCE, areaKey),
                List.of(statement(StatementKind.TARGET, 2040, category)));
    }

    static HeatSupplyArea area(City city, String sourceId, String areaKey, List<SupplyStatement> outlook) {
        return new HeatSupplyArea(city, new SourceReference(sourceId, areaKey), outlook);
    }

    static SupplyStatement statement(StatementKind kind, int year, HeatSupplyCategory category) {
        return new SupplyStatement(kind, Year.of(year), category, Optional.empty(), Optional.empty(), Optional.empty());
    }
}
