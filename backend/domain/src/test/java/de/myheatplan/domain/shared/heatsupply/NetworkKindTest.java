package de.myheatplan.domain.shared.heatsupply;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NetworkKindTest {

    @Test
    void values_are_exactly_those_of_ADR_0004_in_order() {
        assertThat(NetworkKind.values())
                .containsExactly(NetworkKind.DISTRICT_HEATING_EXTENSION, NetworkKind.NEW_HEAT_NETWORK);
    }
}
