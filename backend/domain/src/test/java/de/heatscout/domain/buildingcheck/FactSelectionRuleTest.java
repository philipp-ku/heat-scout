package de.heatscout.domain.buildingcheck;

import static de.heatscout.domain.buildingcheck.BuildingCheckTestFacts.BERLIN_SOURCE;
import static de.heatscout.domain.buildingcheck.BuildingCheckTestFacts.HAMBURG_SOURCE;
import static de.heatscout.domain.buildingcheck.BuildingCheckTestFacts.age;
import static de.heatscout.domain.buildingcheck.BuildingCheckTestFacts.airSource;
import static de.heatscout.domain.buildingcheck.BuildingCheckTestFacts.contained;
import static de.heatscout.domain.buildingcheck.BuildingCheckTestFacts.groundSource;
import static de.heatscout.domain.buildingcheck.BuildingCheckTestFacts.groundSourceWithoutValue;
import static de.heatscout.domain.buildingcheck.BuildingCheckTestFacts.outside;
import static de.heatscout.domain.buildingcheck.BuildingCheckTestFacts.source;
import static de.heatscout.domain.buildingcheck.BuildingCheckTestFacts.type;
import static org.assertj.core.api.Assertions.assertThat;

import de.heatscout.domain.shared.buildingcheck.BuildingAgeClass;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckKind;
import de.heatscout.domain.shared.buildingcheck.BuildingTypeCategory;
import de.heatscout.domain.shared.heatsupply.City;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Rule for the area of a fact (#104 decisions 2 and 4, ADR-0015 decision 4): per kind the containing area, otherwise
 * the nearest one; ties are decided by distance rounded to 0.01 m, source id and area key. An area without a value
 * is never replaced by a neighbour.
 */
class FactSelectionRuleTest {

    private static final String KEY_1 = "1001";
    private static final String KEY_2 = "1002";
    private static final String KEY_3 = "1003";

    @ParameterizedTest
    @EnumSource(City.class)
    void given_no_candidates_when_selecting_then_the_result_has_the_city_and_no_facts(City city) {
        assertThat(FactSelectionRule.select(city, List.of())).isEqualTo(new BuildingCheckResult(city, List.of()));
    }

    @Test
    void given_a_containing_and_a_near_area_when_selecting_then_the_containing_area_wins() {
        BuildingCheckResult result = selectInHamburg(
                outside(groundSource(10), KEY_1, 0.5, HAMBURG_SOURCE),
                contained(groundSource(64), KEY_2, HAMBURG_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(groundSource(64), FactRelation.CONTAINS, HAMBURG_SOURCE));
    }

    /** The containment flag decides, not the distance: a neighbour can be nearer than half a centimetre. */
    @Test
    void given_a_neighbour_at_distance_zero_with_a_smaller_key_when_selecting_then_the_containing_area_wins() {
        BuildingCheckResult result = selectInHamburg(
                outside(groundSource(10), KEY_1, 0.0, HAMBURG_SOURCE),
                contained(groundSource(64), KEY_2, HAMBURG_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(groundSource(64), FactRelation.CONTAINS, HAMBURG_SOURCE));
    }

    @Test
    void given_several_near_areas_when_selecting_then_the_nearest_wins_and_is_marked_as_nearest() {
        BuildingCheckResult result = selectInHamburg(
                outside(groundSource(10), KEY_1, 6.0, HAMBURG_SOURCE),
                outside(groundSource(20), KEY_2, 2.5, HAMBURG_SOURCE),
                outside(groundSource(30), KEY_3, 9.0, HAMBURG_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(groundSource(20), FactRelation.NEAREST, HAMBURG_SOURCE));
    }

    /** 110 pairs of areas overlap in Hamburg. */
    @Test
    void given_two_overlapping_containing_areas_when_selecting_then_the_smallest_key_wins() {
        BuildingCheckResult result = selectInHamburg(
                contained(groundSource(20), KEY_2, HAMBURG_SOURCE), contained(groundSource(10), KEY_1, HAMBURG_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(groundSource(10), FactRelation.CONTAINS, HAMBURG_SOURCE));
    }

    @Test
    void given_two_areas_whose_distances_differ_by_less_than_a_centimetre_when_selecting_then_the_key_decides() {
        BuildingCheckResult result = selectInHamburg(
                outside(groundSource(20), KEY_2, 5.001, HAMBURG_SOURCE),
                outside(groundSource(10), KEY_1, 5.004, HAMBURG_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(groundSource(10), FactRelation.NEAREST, HAMBURG_SOURCE));
    }

    @Test
    void given_two_areas_whose_distances_differ_by_two_centimetres_when_selecting_then_the_nearer_one_wins() {
        BuildingCheckResult result = selectInHamburg(
                outside(groundSource(10), KEY_1, 5.02, HAMBURG_SOURCE),
                outside(groundSource(20), KEY_2, 5.0, HAMBURG_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(groundSource(20), FactRelation.NEAREST, HAMBURG_SOURCE));
    }

    @Test
    void given_equally_near_areas_of_two_sources_when_selecting_then_the_source_id_decides_before_the_key() {
        FactSource otherSource = source("DS-HH-99");

        BuildingCheckResult result = selectInHamburg(
                outside(groundSource(10), KEY_1, 4.0, otherSource),
                outside(groundSource(20), KEY_2, 4.0, HAMBURG_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(groundSource(20), FactRelation.NEAREST, HAMBURG_SOURCE));
    }

    /** Decision 2: the value of another area must not be shown as the own one. */
    @Test
    void given_a_containing_area_without_a_value_next_to_one_with_a_value_when_selecting_then_the_fact_is_absent() {
        BuildingCheckResult result = selectInHamburg(
                contained(groundSourceWithoutValue(), KEY_2, HAMBURG_SOURCE),
                outside(groundSource(64), KEY_1, 1.0, HAMBURG_SOURCE));

        assertThat(result.facts()).isEmpty();
    }

    @Test
    void given_two_containing_areas_of_which_the_first_has_no_value_when_selecting_then_the_fact_is_absent() {
        BuildingCheckResult result = selectInHamburg(
                contained(groundSource(64), KEY_2, HAMBURG_SOURCE),
                contained(groundSourceWithoutValue(), KEY_1, HAMBURG_SOURCE));

        assertThat(result.facts()).isEmpty();
    }

    @Test
    void given_a_nearest_area_without_a_value_when_selecting_then_the_next_area_is_not_used() {
        BuildingCheckResult result = selectInHamburg(
                outside(groundSourceWithoutValue(), KEY_1, 2.0, HAMBURG_SOURCE),
                outside(groundSource(64), KEY_2, 3.0, HAMBURG_SOURCE));

        assertThat(result.facts()).isEmpty();
    }

    @Test
    void given_one_heat_pump_type_without_a_value_when_selecting_then_the_other_type_is_still_present() {
        BuildingCheckResult result = selectInHamburg(
                contained(groundSourceWithoutValue(), KEY_1, HAMBURG_SOURCE),
                contained(airSource(0), KEY_1, HAMBURG_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(airSource(0), FactRelation.CONTAINS, HAMBURG_SOURCE));
    }

    /** The geometry of a Berlin block can differ between the two layers, so type and age are decided separately. */
    @Test
    void given_type_and_age_with_different_areas_when_selecting_then_each_is_decided_independently() {
        BuildingCheckResult result = FactSelectionRule.select(
                City.BERLIN,
                List.of(
                        outside(age(BuildingAgeClass.MIXED), KEY_1, 3.0, BERLIN_SOURCE),
                        outside(age(BuildingAgeClass.BEFORE_1919), KEY_2, 1.0, BERLIN_SOURCE),
                        outside(type(BuildingTypeCategory.TERRACED_HOUSE), KEY_2, 1.0, BERLIN_SOURCE),
                        contained(type(BuildingTypeCategory.UNKNOWN), KEY_1, BERLIN_SOURCE)));

        assertThat(result.city()).isEqualTo(City.BERLIN);
        assertThat(result.factOf(BuildingCheckKind.BUILDING_TYPE))
                .contains(new LookedUpFact(type(BuildingTypeCategory.UNKNOWN), FactRelation.CONTAINS, BERLIN_SOURCE));
        assertThat(result.factOf(BuildingCheckKind.BUILDING_AGE))
                .contains(new LookedUpFact(age(BuildingAgeClass.BEFORE_1919), FactRelation.NEAREST, BERLIN_SOURCE));
    }

    @Test
    void given_candidates_of_the_other_city_when_selecting_then_they_are_ignored() {
        BuildingCheckResult result = selectInHamburg(
                contained(type(BuildingTypeCategory.DETACHED_HOUSE), KEY_1, BERLIN_SOURCE),
                contained(airSource(81), KEY_2, HAMBURG_SOURCE));

        assertThat(result)
                .isEqualTo(new BuildingCheckResult(
                        City.HAMBURG, List.of(new LookedUpFact(airSource(81), FactRelation.CONTAINS, HAMBURG_SOURCE))));
    }

    @Test
    void given_the_same_candidates_in_any_order_when_selecting_then_the_result_is_the_same_in_city_fact_order() {
        List<FactCandidate> candidates = List.of(
                contained(airSource(81), KEY_3, HAMBURG_SOURCE),
                contained(airSource(82), KEY_2, HAMBURG_SOURCE),
                outside(groundSource(10), KEY_2, 4.0, HAMBURG_SOURCE),
                outside(groundSource(20), KEY_1, 4.0, HAMBURG_SOURCE),
                outside(airSource(83), KEY_1, 1.0, HAMBURG_SOURCE));
        BuildingCheckResult expected = new BuildingCheckResult(
                City.HAMBURG,
                List.of(
                        new LookedUpFact(groundSource(20), FactRelation.NEAREST, HAMBURG_SOURCE),
                        new LookedUpFact(airSource(82), FactRelation.CONTAINS, HAMBURG_SOURCE)));

        Random random = new Random(104);
        for (int i = 0; i < 20; i++) {
            List<FactCandidate> shuffled = new ArrayList<>(candidates);
            Collections.shuffle(shuffled, random);

            assertThat(FactSelectionRule.select(City.HAMBURG, shuffled))
                    .as("order %s", shuffled)
                    .isEqualTo(expected);
        }
    }

    private static BuildingCheckResult selectInHamburg(FactCandidate... candidates) {
        return FactSelectionRule.select(City.HAMBURG, List.of(candidates));
    }
}
