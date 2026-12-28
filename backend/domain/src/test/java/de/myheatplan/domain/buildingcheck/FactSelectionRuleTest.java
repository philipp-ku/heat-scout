package de.myheatplan.domain.buildingcheck;

import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.BERLIN_SOLAR_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.BERLIN_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.BERLIN_YIELD_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.HAMBURG_SOLAR_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.HAMBURG_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.age;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.airSource;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.contained;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.groundSource;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.groundSourceWithoutValue;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.groundYield;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.groundYieldWithoutValue;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.outside;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.solar;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.solarWithNote;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.solarWithoutValue;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.source;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.type;
import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYieldClass;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Rule for the area of a fact (#104 decisions 2 and 4, ADR-0015 decision 4): per kind the containing area, otherwise
 * the nearest one; ties are decided by distance rounded to 0.01 m, source id and area key. An area without a value
 * is never replaced by a neighbour. A fact of a single building needs exactly one containing building (#141, ADR-0016).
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

    // --- facts of a single building (#141, ADR-0016) ---

    /** #141 criteria 1 and 2: 0 modules is a value, too. */
    @ParameterizedTest(name = "{0} modules")
    @ValueSource(ints = {0, 30})
    void given_exactly_one_containing_building_when_selecting_then_its_value_is_the_fact(int moduleCount) {
        assertThat(selectInBerlin(contained(solar(moduleCount), KEY_1, BERLIN_SOLAR_SOURCE)))
                .isEqualTo(solarResult(moduleCount));
    }

    /** #141 criterion 3: a location on the edge of a building is contained at distance 0. */
    @Test
    void
            given_a_location_on_the_edge_of_one_building_next_to_another_when_selecting_then_the_building_with_the_edge_counts() {
        assertThat(selectInBerlin(
                        outside(solar(10), KEY_1, 0.0, BERLIN_SOLAR_SOURCE),
                        new FactCandidate(solar(30), KEY_2, true, 0.0, BERLIN_SOLAR_SOURCE)))
                .isEqualTo(solarResult(30));
    }

    /** #141 criterion 3: the building is not certain, even if only one of the two has a value. */
    @Test
    void given_two_containing_buildings_when_selecting_then_the_fact_is_absent() {
        assertThat(selectInBerlin(
                                contained(solar(10), KEY_1, BERLIN_SOLAR_SOURCE),
                                contained(solar(30), KEY_2, BERLIN_SOLAR_SOURCE))
                        .facts())
                .isEmpty();
        assertThat(selectInBerlin(
                                contained(solar(10), KEY_1, BERLIN_SOLAR_SOURCE),
                                contained(solarWithoutValue(), KEY_2, BERLIN_SOLAR_SOURCE))
                        .facts())
                .isEmpty();
    }

    /** #141 criterion 3: unlike for areas, the boundary tolerance does not apply. */
    @ParameterizedTest(name = "{0} m")
    @ValueSource(doubles = {0.0, 0.01, 10.0})
    void given_a_location_outside_the_only_near_building_when_selecting_then_the_fact_is_absent(double distance) {
        assertThat(selectInBerlin(outside(solar(30), KEY_1, distance, BERLIN_SOLAR_SOURCE))
                        .facts())
                .isEmpty();
    }

    /** #141 criterion 3. */
    @Test
    void given_a_containing_building_without_a_value_next_to_one_with_a_value_when_selecting_then_the_fact_is_absent() {
        assertThat(selectInBerlin(
                                outside(solar(30), KEY_1, 0.01, BERLIN_SOLAR_SOURCE),
                                contained(solarWithoutValue(), KEY_2, BERLIN_SOLAR_SOURCE))
                        .facts())
                .isEmpty();
    }

    @Test
    void given_a_containing_building_next_to_others_when_selecting_then_the_neighbours_do_not_matter() {
        assertThat(selectInBerlin(
                        outside(solar(10), KEY_1, 0.01, BERLIN_SOLAR_SOURCE),
                        contained(solar(30), KEY_2, BERLIN_SOLAR_SOURCE),
                        outside(solarWithoutValue(), KEY_3, 0.5, BERLIN_SOLAR_SOURCE)))
                .isEqualTo(solarResult(30));
    }

    /** ADR-0016: area facts keep the rule of ADR-0015, whatever the buildings are. */
    @Test
    void given_a_location_outside_every_building_and_block_when_selecting_then_only_the_area_fact_uses_the_nearest() {
        BuildingCheckResult result = selectInBerlin(
                outside(solar(30), KEY_1, 1.0, BERLIN_SOLAR_SOURCE),
                outside(type(BuildingTypeCategory.TERRACED_HOUSE), KEY_1, 1.0, BERLIN_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(
                        type(BuildingTypeCategory.TERRACED_HOUSE), FactRelation.NEAREST, BERLIN_SOURCE));
    }

    /** ADR-0016: areas do not count as buildings, and two containing areas are still decided by their key. */
    @Test
    void given_one_containing_building_in_two_overlapping_blocks_when_selecting_then_each_fact_follows_its_own_rule() {
        BuildingCheckResult result = selectInBerlin(
                contained(solar(30), KEY_3, BERLIN_SOLAR_SOURCE),
                contained(type(BuildingTypeCategory.DETACHED_HOUSE), KEY_2, BERLIN_SOURCE),
                contained(type(BuildingTypeCategory.TERRACED_HOUSE), KEY_1, BERLIN_SOURCE));

        assertThat(result.facts())
                .containsExactly(
                        new LookedUpFact(
                                type(BuildingTypeCategory.TERRACED_HOUSE), FactRelation.CONTAINS, BERLIN_SOURCE),
                        new LookedUpFact(solar(30), FactRelation.CONTAINS, BERLIN_SOLAR_SOURCE));
    }

    // --- solar potential of Hamburg (#147): the same rule for single buildings ---

    /** #147 criteria 1 and 3: the note is part of the fact. */
    @Test
    void given_exactly_one_containing_building_in_Hamburg_when_selecting_then_its_value_with_the_note_is_the_fact() {
        BuildingCheckResult result = selectInHamburg(
                outside(solar(10), KEY_1, 0.01, HAMBURG_SOLAR_SOURCE),
                contained(solarWithNote(12.5), KEY_2, HAMBURG_SOLAR_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(solarWithNote(12.5), FactRelation.CONTAINS, HAMBURG_SOLAR_SOURCE));
    }

    /** #147 criterion 2: 19 of 45,858 Hamburg addresses are inside two buildings. */
    @Test
    void given_two_containing_buildings_in_Hamburg_when_selecting_then_the_fact_is_absent() {
        assertThat(selectInHamburg(
                                contained(solar(10), KEY_1, HAMBURG_SOLAR_SOURCE),
                                contained(solar(30), KEY_2, HAMBURG_SOLAR_SOURCE))
                        .facts())
                .isEmpty();
    }

    /** #147 criterion 2: the nearest area still counts for the heat pumps, but never the nearest building. */
    @Test
    void given_only_a_building_nearby_in_Hamburg_when_selecting_then_only_the_heat_pump_potential_is_the_fact() {
        BuildingCheckResult result = selectInHamburg(
                outside(solar(30), KEY_1, 0.01, HAMBURG_SOLAR_SOURCE),
                outside(groundSource(64), KEY_1, 0.01, HAMBURG_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(groundSource(64), FactRelation.NEAREST, HAMBURG_SOURCE));
    }

    /** #147 criterion 2. */
    @Test
    void given_a_containing_building_without_a_value_in_Hamburg_when_selecting_then_the_fact_is_absent() {
        assertThat(selectInHamburg(
                                contained(solarWithoutValue(), KEY_2, HAMBURG_SOLAR_SOURCE),
                                outside(solar(30), KEY_1, 0.01, HAMBURG_SOLAR_SOURCE))
                        .facts())
                .isEmpty();
    }

    // --- ground-source yield (#142): the rule for areas ---

    @Test
    void given_a_containing_and_a_near_yield_area_when_selecting_then_the_containing_area_wins() {
        BuildingCheckResult result = selectInBerlin(
                outside(groundYield(GroundSourceYieldClass.ABOVE_45), KEY_1, 0.5, BERLIN_YIELD_SOURCE),
                contained(groundYield(GroundSourceYieldClass.FROM_30_TO_35), KEY_2, BERLIN_YIELD_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(
                        groundYield(GroundSourceYieldClass.FROM_30_TO_35), FactRelation.CONTAINS, BERLIN_YIELD_SOURCE));
    }

    @Test
    void given_only_near_yield_areas_when_selecting_then_the_nearest_wins_and_is_marked_as_nearest() {
        BuildingCheckResult result = selectInBerlin(
                outside(groundYield(GroundSourceYieldClass.ABOVE_45), KEY_1, 6.0, BERLIN_YIELD_SOURCE),
                outside(groundYield(GroundSourceYieldClass.FROM_35_TO_40), KEY_2, 2.5, BERLIN_YIELD_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(
                        groundYield(GroundSourceYieldClass.FROM_35_TO_40), FactRelation.NEAREST, BERLIN_YIELD_SOURCE));
    }

    /** US-307 AC4: only the yield is absent; a neighbour never fills the gap. */
    @Test
    void given_a_yield_area_without_a_class_next_to_one_with_a_class_when_selecting_then_only_the_yield_is_absent() {
        BuildingCheckResult result = selectInBerlin(
                contained(groundYieldWithoutValue(), KEY_2, BERLIN_YIELD_SOURCE),
                outside(groundYield(GroundSourceYieldClass.FROM_30_TO_35), KEY_1, 1.0, BERLIN_YIELD_SOURCE),
                contained(type(BuildingTypeCategory.DETACHED_HOUSE), KEY_1, BERLIN_SOURCE));

        assertThat(result.facts())
                .containsExactly(new LookedUpFact(
                        type(BuildingTypeCategory.DETACHED_HOUSE), FactRelation.CONTAINS, BERLIN_SOURCE));
    }

    private static BuildingCheckResult solarResult(int moduleCount) {
        return new BuildingCheckResult(
                City.BERLIN, List.of(new LookedUpFact(solar(moduleCount), FactRelation.CONTAINS, BERLIN_SOLAR_SOURCE)));
    }

    private static BuildingCheckResult selectInBerlin(FactCandidate... candidates) {
        return FactSelectionRule.select(City.BERLIN, List.of(candidates));
    }

    private static BuildingCheckResult selectInHamburg(FactCandidate... candidates) {
        return FactSelectionRule.select(City.HAMBURG, List.of(candidates));
    }
}
