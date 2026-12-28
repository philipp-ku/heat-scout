package de.myheatplan.domain.shared.heatsupply;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HeatSupplyQualifierTest {

    @Test
    void values_are_exactly_those_of_ADR_0004_in_order() {
        assertThat(HeatSupplyQualifier.values())
                .containsExactly(
                        HeatSupplyQualifier.HIGH_SUITABILITY,
                        HeatSupplyQualifier.SUITABILITY_GIVEN,
                        HeatSupplyQualifier.OWN_INITIATIVE_REQUIRED,
                        HeatSupplyQualifier.EQUALLY_SUITED_FOR_DECENTRALISED);
    }
}
