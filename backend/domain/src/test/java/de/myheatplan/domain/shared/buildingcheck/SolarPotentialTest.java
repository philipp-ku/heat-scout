package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.net.URI;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The solar potential of one building (#146, #159, US-306, ADR-0015). */
class SolarPotentialTest {

    private static final Optional<SolarCapacity> CAPACITY = Optional.of(new SolarCapacity(40.0, Optional.of(252.0)));
    private static final Optional<SolarCapacity> NO_ROOF_AREA = Optional.of(new SolarCapacity(0.0, Optional.of(0.0)));
    private static final Optional<URI> CALCULATOR_URL =
            Optional.of(URI.create("https://solarrechner.berlin.de/solarrechner?g=52.5,%2013.6"));
    private static final Optional<SolarNote> NO_NOTE = Optional.empty();

    @Test
    void given_capacity_monument_and_link_when_created_then_all_are_kept() {
        SolarPotential potential = new SolarPotential(CAPACITY, Optional.of(true), CALCULATOR_URL, NO_NOTE);

        assertThat(potential.capacity()).isEqualTo(CAPACITY);
        assertThat(potential.monument()).contains(true);
        assertThat(potential.calculatorUrl()).isEqualTo(CALCULATOR_URL);
        assertThat(potential.note()).isEmpty();
    }

    /** #159 criterion 5. */
    @Test
    void given_a_note_when_created_then_it_is_kept_and_the_potential_differs_from_the_one_without_it() {
        Optional<SolarCapacity> withoutArea = Optional.of(new SolarCapacity(40.0, Optional.empty()));
        Optional<SolarNote> note = Optional.of(SolarNote.AREA_CONTRADICTS_POWER);

        SolarPotential potential = new SolarPotential(withoutArea, Optional.empty(), CALCULATOR_URL, note);

        assertThat(potential.note()).contains(SolarNote.AREA_CONTRADICTS_POWER);
        assertThat(potential).isNotEqualTo(new SolarPotential(withoutArea, Optional.empty(), CALCULATOR_URL, NO_NOTE));
    }

    @Test
    void given_no_usable_values_when_created_then_they_are_empty_and_differ_from_no_roof_area_and_no_monument() {
        SolarPotential missing = withoutValues();

        assertThat(missing.capacity()).isEmpty();
        assertThat(missing.monument()).isEmpty();
        assertThat(missing.calculatorUrl()).isEmpty();
        assertThat(missing)
                .isNotEqualTo(new SolarPotential(NO_ROOF_AREA, Optional.empty(), Optional.empty(), NO_NOTE))
                .isNotEqualTo(new SolarPotential(Optional.empty(), Optional.of(false), Optional.empty(), NO_NOTE));
    }

    @Test
    void given_a_fact_with_and_without_capacity_when_asked_for_the_kind_then_it_is_solar_potential() {
        BuildingCheckFact withCapacity = new SolarPotential(CAPACITY, Optional.of(false), CALCULATOR_URL, NO_NOTE);
        BuildingCheckFact withoutCapacity = withoutValues();

        assertThat(withCapacity.kind()).isEqualTo(BuildingCheckKind.SOLAR_POTENTIAL);
        assertThat(withoutCapacity.kind()).isEqualTo(BuildingCheckKind.SOLAR_POTENTIAL);
    }

    @Test
    void given_a_capacity_without_monument_and_link_when_asked_for_a_value_then_it_has_one() {
        BuildingCheckFact fact = new SolarPotential(CAPACITY, Optional.empty(), Optional.empty(), NO_NOTE);

        assertThat(fact.hasValue()).isTrue();
    }

    /** #146 criterion 2, #159 criterion 3: "no suitable roof area" is a statement of the source, so it is a value. */
    @Test
    void given_a_power_of_0_when_asked_for_a_value_then_it_has_one() {
        BuildingCheckFact fact = new SolarPotential(NO_ROOF_AREA, Optional.of(false), CALCULATOR_URL, NO_NOTE);

        assertThat(fact.hasValue()).isTrue();
    }

    @Test
    void given_monument_and_link_but_no_capacity_when_asked_for_a_value_then_it_has_none() {
        BuildingCheckFact fact = new SolarPotential(Optional.empty(), Optional.of(true), CALCULATOR_URL, NO_NOTE);

        assertThat(fact.hasValue()).isFalse();
    }

    @Test
    void given_a_null_capacity_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SolarPotential(null, Optional.of(false), CALCULATOR_URL, NO_NOTE));
    }

    @Test
    void given_a_null_monument_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SolarPotential(CAPACITY, null, CALCULATOR_URL, NO_NOTE));
    }

    @Test
    void given_a_null_calculator_url_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SolarPotential(CAPACITY, Optional.of(false), null, NO_NOTE));
    }

    @Test
    void given_a_null_note_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SolarPotential(CAPACITY, Optional.of(false), CALCULATOR_URL, null));
    }

    private static SolarPotential withoutValues() {
        return new SolarPotential(Optional.empty(), Optional.empty(), Optional.empty(), NO_NOTE);
    }
}
