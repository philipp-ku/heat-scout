package de.myheatplan.domain.shared.heatsupply;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Cities of the prototype; the display name is used for the search text of an address and for the formatted address
 * of the search response (#71, decision 4 as amended: a new city only adds a constant with its display name).
 */
class CityTest {

    @Test
    void values_are_exactly_Berlin_and_Hamburg_in_order() {
        assertThat(City.values()).containsExactly(City.BERLIN, City.HAMBURG);
    }

    @Test
    void given_Berlin_when_asking_for_its_display_name_then_it_is_Berlin() {
        assertThat(City.BERLIN.displayName()).isEqualTo("Berlin");
    }

    @Test
    void given_Hamburg_when_asking_for_its_display_name_then_it_is_Hamburg() {
        assertThat(City.HAMBURG.displayName()).isEqualTo("Hamburg");
    }
}
