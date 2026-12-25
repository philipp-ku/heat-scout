package de.heatscout.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.net.URI;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The solar potential of one building (#146, US-306, ADR-0015). */
class SolarPotentialTest {

    private static final Optional<SolarCapacity> CAPACITY = Optional.of(new SolarCapacity(252.0, 100, 40.0));
    private static final Optional<SolarCapacity> NO_ROOF_AREA = Optional.of(new SolarCapacity(0.0, 0, 0.0));
    private static final Optional<URI> CALCULATOR_URL =
            Optional.of(URI.create("https://solarrechner.berlin.de/solarrechner?g=52.5,%2013.6"));

    @Test
    void given_capacity_monument_and_link_when_created_then_all_are_kept() {
        SolarPotential potential = new SolarPotential(CAPACITY, Optional.of(true), CALCULATOR_URL);

        assertThat(potential.capacity()).isEqualTo(CAPACITY);
        assertThat(potential.monument()).contains(true);
        assertThat(potential.calculatorUrl()).isEqualTo(CALCULATOR_URL);
    }

    @Test
    void given_no_usable_values_when_created_then_they_are_empty_and_differ_from_0_modules_and_no_monument() {
        SolarPotential missing = new SolarPotential(Optional.empty(), Optional.empty(), Optional.empty());

        assertThat(missing.capacity()).isEmpty();
        assertThat(missing.monument()).isEmpty();
        assertThat(missing.calculatorUrl()).isEmpty();
        assertThat(missing)
                .isNotEqualTo(new SolarPotential(NO_ROOF_AREA, Optional.empty(), Optional.empty()))
                .isNotEqualTo(new SolarPotential(Optional.empty(), Optional.of(false), Optional.empty()));
    }

    @Test
    void given_a_fact_with_and_without_capacity_when_asked_for_the_kind_then_it_is_solar_potential() {
        BuildingCheckFact withCapacity = new SolarPotential(CAPACITY, Optional.of(false), CALCULATOR_URL);
        BuildingCheckFact withoutCapacity = new SolarPotential(Optional.empty(), Optional.empty(), Optional.empty());

        assertThat(withCapacity.kind()).isEqualTo(BuildingCheckKind.SOLAR_POTENTIAL);
        assertThat(withoutCapacity.kind()).isEqualTo(BuildingCheckKind.SOLAR_POTENTIAL);
    }

    @Test
    void given_a_capacity_without_monument_and_link_when_asked_for_a_value_then_it_has_one() {
        BuildingCheckFact fact = new SolarPotential(CAPACITY, Optional.empty(), Optional.empty());

        assertThat(fact.hasValue()).isTrue();
    }

    /** #146 criterion 2: "no suitable roof area" is a statement of the source, so it is a value. */
    @Test
    void given_0_modules_when_asked_for_a_value_then_it_has_one() {
        BuildingCheckFact fact = new SolarPotential(NO_ROOF_AREA, Optional.of(false), CALCULATOR_URL);

        assertThat(fact.hasValue()).isTrue();
    }

    @Test
    void given_monument_and_link_but_no_capacity_when_asked_for_a_value_then_it_has_none() {
        BuildingCheckFact fact = new SolarPotential(Optional.empty(), Optional.of(true), CALCULATOR_URL);

        assertThat(fact.hasValue()).isFalse();
    }

    @Test
    void given_a_null_capacity_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SolarPotential(null, Optional.of(false), CALCULATOR_URL));
    }

    @Test
    void given_a_null_monument_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SolarPotential(CAPACITY, null, CALCULATOR_URL));
    }

    @Test
    void given_a_null_calculator_url_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SolarPotential(CAPACITY, Optional.of(false), null));
    }
}
