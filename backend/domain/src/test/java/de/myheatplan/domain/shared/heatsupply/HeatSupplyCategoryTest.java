package de.myheatplan.domain.shared.heatsupply;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HeatSupplyCategoryTest {

    @Test
    void values_are_exactly_those_of_ADR_0004_in_order() {
        assertThat(HeatSupplyCategory.values())
                .containsExactly(
                        HeatSupplyCategory.HEAT_NETWORK_EXISTING,
                        HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                        HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                        HeatSupplyCategory.DECENTRALISED,
                        HeatSupplyCategory.NO_RELEVANT_HEAT_DEMAND,
                        HeatSupplyCategory.NO_INFORMATION,
                        HeatSupplyCategory.UNKNOWN);
    }
}
