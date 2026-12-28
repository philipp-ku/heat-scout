package de.myheatplan.domain.shared.heatsupply;

import java.time.Year;
import java.util.Objects;
import java.util.Optional;

/** One statement of a heat plan about the heat supply of an area in a reference year. */
public record SupplyStatement(
        StatementKind kind,
        Year referenceYear,
        HeatSupplyCategory category,
        Optional<HeatSupplyQualifier> qualifier,
        Optional<ExpectedPeriod> expectedPeriod,
        Optional<NetworkKind> networkKind) {

    public SupplyStatement {
        Objects.requireNonNull(kind, "kind must not be null");
        Objects.requireNonNull(referenceYear, "referenceYear must not be null");
        Objects.requireNonNull(category, "category must not be null");
        Objects.requireNonNull(qualifier, "qualifier must not be null");
        Objects.requireNonNull(expectedPeriod, "expectedPeriod must not be null");
        Objects.requireNonNull(networkKind, "networkKind must not be null");
        requireOnlyWithCategory(qualifier, "qualifier", category, HeatSupplyCategory.HEAT_NETWORK_POSSIBLE);
        requireOnlyWithCategory(expectedPeriod, "expectedPeriod", category, HeatSupplyCategory.HEAT_NETWORK_PLANNED);
    }

    private static void requireOnlyWithCategory(
            Optional<?> value, String name, HeatSupplyCategory actual, HeatSupplyCategory allowed) {
        if (value.isPresent() && actual != allowed) {
            throw new IllegalArgumentException(name + " " + value.get() + " is only allowed with category " + allowed
                    + " but category is " + actual);
        }
    }
}
