package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** The solar potential of one building (#146, #159, #192, US-306, US-308, ADR-0015, ADR-0017). */
class SolarPotentialTest {

    private static final Optional<SolarCapacity> CAPACITY = Optional.of(new SolarCapacity(40.0, Optional.of(252.0)));
    private static final Optional<SolarCapacity> NO_ROOF_AREA = Optional.of(new SolarCapacity(0.0, Optional.of(0.0)));
    private static final Optional<URI> CALCULATOR_URL =
            Optional.of(URI.create("https://solarrechner.berlin.de/solarrechner?g=52.5,%2013.6"));
    private static final Optional<SolarNote> NO_NOTE = Optional.empty();
    private static final RoofSide SOUTH_SIDE = new RoofSide(25.0, 950.0, 35.0, Optional.of(180.0));
    private static final RoofSide FLAT_SIDE = new RoofSide(15.0, 900.0, 2.0, Optional.empty());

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

    // --- roof sides (#192, US-308) ---

    @Test
    void given_a_source_without_roof_sides_when_created_then_the_list_is_empty() {
        SolarPotential potential = new SolarPotential(CAPACITY, Optional.of(true), CALCULATOR_URL, NO_NOTE);

        assertThat(potential.roofSides()).isEmpty();
        assertThat(potential)
                .isEqualTo(new SolarPotential(CAPACITY, Optional.of(true), CALCULATOR_URL, NO_NOTE, List.of()));
    }

    @Test
    void given_roof_sides_next_to_a_power_when_created_then_they_are_kept_in_their_order() {
        SolarPotential potential = withSides(CAPACITY, List.of(SOUTH_SIDE, FLAT_SIDE));

        assertThat(potential.roofSides()).containsExactly(SOUTH_SIDE, FLAT_SIDE);
        assertThat(potential).isNotEqualTo(withSides(CAPACITY, List.of()));
    }

    @Test
    void given_a_potential_when_the_given_or_the_returned_list_is_changed_then_the_potential_stays_the_same() {
        List<RoofSide> sides = new ArrayList<>(List.of(SOUTH_SIDE));
        SolarPotential potential = withSides(CAPACITY, sides);

        sides.add(FLAT_SIDE);

        assertThat(potential.roofSides()).containsExactly(SOUTH_SIDE).isUnmodifiable();
    }

    static Stream<Optional<SolarCapacity>> capacitiesWithoutPower() {
        return Stream.of(Optional.empty(), NO_ROOF_AREA);
    }

    @ParameterizedTest
    @MethodSource("capacitiesWithoutPower")
    void given_no_power_above_0_when_created_with_roof_sides_then_it_fails(Optional<SolarCapacity> capacity) {
        assertThatIllegalArgumentException().isThrownBy(() -> withSides(capacity, List.of(SOUTH_SIDE)));
    }

    @ParameterizedTest
    @MethodSource("capacitiesWithoutPower")
    void given_no_power_above_0_when_created_with_an_empty_list_then_it_is_allowed(Optional<SolarCapacity> capacity) {
        assertThat(withSides(capacity, List.of()).roofSides()).isEmpty();
    }

    @Test
    void given_null_as_list_or_as_side_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> withSides(CAPACITY, null));
        assertThatNullPointerException().isThrownBy(() -> withSides(CAPACITY, Arrays.asList(SOUTH_SIDE, null)));
    }

    @Test
    void given_a_potential_when_roof_sides_are_set_then_a_copy_has_them_and_all_other_values() {
        Optional<SolarCapacity> withoutArea = Optional.of(new SolarCapacity(40.0, Optional.empty()));
        Optional<SolarNote> note = Optional.of(SolarNote.AREA_CONTRADICTS_POWER);
        SolarPotential original =
                new SolarPotential(withoutArea, Optional.of(true), CALCULATOR_URL, note, List.of(SOUTH_SIDE));

        SolarPotential copy = original.withRoofSides(List.of(FLAT_SIDE));

        assertThat(copy)
                .isEqualTo(
                        new SolarPotential(withoutArea, Optional.of(true), CALCULATOR_URL, note, List.of(FLAT_SIDE)));
        assertThat(original.roofSides()).containsExactly(SOUTH_SIDE);
    }

    @Test
    void given_no_power_when_roof_sides_are_set_then_only_an_empty_list_is_allowed() {
        SolarPotential missing = withoutValues();

        assertThat(missing.withRoofSides(List.of())).isEqualTo(missing);
        assertThatIllegalArgumentException().isThrownBy(() -> missing.withRoofSides(List.of(SOUTH_SIDE)));
    }

    private static SolarPotential withSides(Optional<SolarCapacity> capacity, List<RoofSide> sides) {
        return new SolarPotential(capacity, Optional.empty(), CALCULATOR_URL, NO_NOTE, sides);
    }

    private static SolarPotential withoutValues() {
        return new SolarPotential(Optional.empty(), Optional.empty(), Optional.empty(), NO_NOTE);
    }
}
