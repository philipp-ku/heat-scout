package de.heatscout.domain.shared.heatsupply;

import java.util.Optional;

/** One statement of a heat plan about the heat supply of an area in a reference year. */
public record SupplyStatement(
        StatementKind kind,
        int referenceYear,
        HeatSupplyCategory category,
        Optional<HeatSupplyQualifier> qualifier,
        Optional<ExpectedPeriod> expectedPeriod,
        Optional<NetworkKind> networkKind) {
    // Stub for TDD (#22): validation to be implemented
}
