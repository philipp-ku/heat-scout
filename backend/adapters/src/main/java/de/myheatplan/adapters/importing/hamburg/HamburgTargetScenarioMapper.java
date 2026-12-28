package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.Map;
import java.util.Optional;

/**
 * Maps the German values of the Hamburg target scenario attribute {@code empfehlung} to a target statement
 * for 2040 (ADR-0004). Values are compared exactly.
 */
public final class HamburgTargetScenarioMapper {

    private static final Year TARGET_YEAR = Year.of(2040);

    private static final Map<String, TargetMapping> MAPPINGS = Map.of(
            "Vorhandenes Wärmenetz und Wärmenetzverdichtung",
            TargetMapping.of(HeatSupplyCategory.HEAT_NETWORK_EXISTING),
            "Wärmenetzausbau ab 2026",
            TargetMapping.plannedFrom(2026),
            "Wärmenetzausbau ab 2030",
            TargetMapping.plannedFrom(2030),
            "Wärmenetzausbau ab 2035",
            TargetMapping.plannedFrom(2035),
            "Wärmenetzausbau, Eigeninitiative notwendig",
            TargetMapping.possible(HeatSupplyQualifier.OWN_INITIATIVE_REQUIRED),
            "Für dezentral und Wärmenetz gleichwertig geeignet",
            TargetMapping.possible(HeatSupplyQualifier.EQUALLY_SUITED_FOR_DECENTRALISED),
            "Dezentrale Wärmeversorgung",
            TargetMapping.of(HeatSupplyCategory.DECENTRALISED));

    private static final TargetMapping NO_INFORMATION = TargetMapping.of(HeatSupplyCategory.NO_INFORMATION);
    private static final TargetMapping UNKNOWN = TargetMapping.of(HeatSupplyCategory.UNKNOWN);

    /**
     * Creates the target statement for 2040.
     *
     * @param recommendation value of {@code empfehlung}; empty if the attribute was absent
     */
    public SupplyStatement toStatement(Optional<String> recommendation) {
        TargetMapping mapping = recommendation
                .map(value -> MAPPINGS.getOrDefault(value, UNKNOWN))
                .orElse(NO_INFORMATION);
        return new SupplyStatement(
                StatementKind.TARGET,
                TARGET_YEAR,
                mapping.category(),
                mapping.qualifier(),
                mapping.expectedPeriod(),
                Optional.empty());
    }

    /** Returns whether the value is in the mapping table; an absent value is known. */
    public boolean isKnown(Optional<String> recommendation) {
        return recommendation.map(MAPPINGS::containsKey).orElse(true);
    }

    private record TargetMapping(
            HeatSupplyCategory category,
            Optional<HeatSupplyQualifier> qualifier,
            Optional<ExpectedPeriod> expectedPeriod) {

        static TargetMapping of(HeatSupplyCategory category) {
            return new TargetMapping(category, Optional.empty(), Optional.empty());
        }

        static TargetMapping possible(HeatSupplyQualifier qualifier) {
            return new TargetMapping(
                    HeatSupplyCategory.HEAT_NETWORK_POSSIBLE, Optional.of(qualifier), Optional.empty());
        }

        static TargetMapping plannedFrom(int from) {
            return new TargetMapping(
                    HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                    Optional.empty(),
                    Optional.of(new ExpectedPeriod(Optional.of(Year.of(from)), Optional.empty())));
        }
    }
}
