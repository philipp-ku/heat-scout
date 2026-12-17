package de.heatscout.domain.shared.heatsupply;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CityTest {

    @Test
    void values_are_exactly_Berlin_and_Hamburg_in_order() {
        assertThat(City.values()).containsExactly(City.BERLIN, City.HAMBURG);
    }
}
