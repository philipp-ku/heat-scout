package de.myheatplan.domain.search;

import static de.myheatplan.domain.search.SearchTestAreas.BERLIN_SOURCE;
import static de.myheatplan.domain.search.SearchTestAreas.HAMBURG_SOURCE;
import static de.myheatplan.domain.search.SearchTestAreas.area;
import static de.myheatplan.domain.search.SearchTestAreas.berlin;
import static de.myheatplan.domain.search.SearchTestAreas.hamburg;
import static de.myheatplan.domain.search.SearchTestAreas.statement;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import java.time.Year;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

/**
 * Boundary rules of Q-005 (#72 criteria 1–4, US-202 AC1–AC5): candidates are ordered by distance rounded to 0.01 m,
 * then source id, then area key; the first containing candidate is the primary area ({@code CONTAINS}), otherwise
 * the first candidate ({@code NEAREST}); every further category profile adds one {@code NEARBY} area.
 */
class BoundaryRuleTest {

    private static final HeatSupplyCategory DECENTRALISED = HeatSupplyCategory.DECENTRALISED;
    private static final HeatSupplyCategory PLANNED = HeatSupplyCategory.HEAT_NETWORK_PLANNED;
    private static final HeatSupplyCategory EXISTING = HeatSupplyCategory.HEAT_NETWORK_EXISTING;

    private static final String KEY_1 = "0011000011000001";
    private static final String KEY_2 = "0011000011000002";
    private static final String KEY_3 = "0011000011000003";
    private static final String KEY_4 = "0011000011000004";

    @Test
    void given_no_candidates_when_selecting_then_the_result_is_no_information() {
        AreaLookupResult result = BoundaryRule.select(List.of());

        assertThat(result).isEqualTo(AreaLookupResult.noInformation());
    }

    @Test
    void given_one_containing_candidate_when_selecting_then_it_is_inside_with_its_uncovered_years() {
        HeatSupplyArea hamburgArea = hamburg("4711", PLANNED);

        AreaLookupResult result = BoundaryRule.select(List.of(contained(hamburgArea)));

        assertThat(result.kind()).isEqualTo(LookupResultKind.INSIDE);
        assertThat(result.boundary()).isFalse();
        assertThat(result.areas())
                .containsExactly(new LookedUpArea(
                        hamburgArea,
                        AreaRelation.CONTAINS,
                        List.of(Year.of(2025), Year.of(2030), Year.of(2035), Year.of(2045))));
    }

    /** US-202 AC4: only areas with the same category within the tolerance, so one area and no boundary hint. */
    @Test
    void given_neighbours_with_the_same_category_when_selecting_then_they_are_dropped_and_there_is_no_boundary() {
        HeatSupplyArea primary = berlin(KEY_2, DECENTRALISED);

        AreaLookupResult result = BoundaryRule.select(List.of(
                contained(primary),
                outside(berlin(KEY_1, DECENTRALISED), 3.0),
                outside(berlin(KEY_3, DECENTRALISED), 7.5)));

        assertThat(result.kind()).isEqualTo(LookupResultKind.INSIDE);
        assertThat(result.boundary()).isFalse();
        assertThat(relations(result)).containsExactly(tuple(KEY_2, AreaRelation.CONTAINS));
    }

    /** US-202 AC3: one area for each further distinct category, here the nearer of two. */
    @Test
    void given_two_neighbours_of_one_other_category_when_selecting_then_only_the_nearer_one_is_nearby() {
        AreaLookupResult result = BoundaryRule.select(List.of(
                contained(berlin(KEY_1, DECENTRALISED)),
                outside(berlin(KEY_2, PLANNED), 8.0),
                outside(berlin(KEY_3, PLANNED), 4.0)));

        assertThat(result.kind()).isEqualTo(LookupResultKind.INSIDE);
        assertThat(result.boundary()).isTrue();
        assertThat(relations(result))
                .containsExactly(tuple(KEY_1, AreaRelation.CONTAINS), tuple(KEY_3, AreaRelation.NEARBY));
    }

    @Test
    void given_neighbours_of_two_other_categories_when_selecting_then_both_are_nearby_ordered_by_distance() {
        AreaLookupResult result = BoundaryRule.select(List.of(
                contained(berlin(KEY_1, DECENTRALISED)),
                outside(berlin(KEY_2, EXISTING), 9.0),
                outside(berlin(KEY_3, PLANNED), 2.0)));

        assertThat(result.boundary()).isTrue();
        assertThat(relations(result))
                .containsExactly(
                        tuple(KEY_1, AreaRelation.CONTAINS),
                        tuple(KEY_3, AreaRelation.NEARBY),
                        tuple(KEY_2, AreaRelation.NEARBY));
    }

    @Test
    void given_a_point_on_a_shared_edge_of_two_categories_when_selecting_then_the_smallest_key_is_primary() {
        AreaLookupResult result = BoundaryRule.select(
                List.of(contained(berlin(KEY_2, PLANNED)), contained(berlin(KEY_1, DECENTRALISED))));

        assertThat(result.kind()).isEqualTo(LookupResultKind.INSIDE);
        assertThat(result.boundary()).isTrue();
        assertThat(relations(result))
                .containsExactly(tuple(KEY_1, AreaRelation.CONTAINS), tuple(KEY_2, AreaRelation.NEARBY));
    }

    @Test
    void given_a_point_on_a_shared_edge_of_the_same_category_when_selecting_then_the_other_area_is_dropped() {
        AreaLookupResult result = BoundaryRule.select(
                List.of(contained(berlin(KEY_2, DECENTRALISED)), contained(berlin(KEY_1, DECENTRALISED))));

        assertThat(result.boundary()).isFalse();
        assertThat(relations(result)).containsExactly(tuple(KEY_1, AreaRelation.CONTAINS));
    }

    /** Overlapping areas of different sources: the source id is compared before the area key. */
    @Test
    void given_overlapping_containing_areas_of_two_sources_when_selecting_then_the_smaller_source_id_is_primary() {
        HeatSupplyArea berlinArea = area(
                City.BERLIN,
                BERLIN_SOURCE,
                "9999999999999999",
                List.of(statement(StatementKind.TARGET, 2040, DECENTRALISED)));
        HeatSupplyArea hamburgArea = area(
                City.HAMBURG,
                HAMBURG_SOURCE,
                "0000000000000001",
                List.of(statement(StatementKind.TARGET, 2040, PLANNED)));

        AreaLookupResult result = BoundaryRule.select(List.of(contained(hamburgArea), contained(berlinArea)));

        assertThat(result.areas())
                .extracting(LookedUpArea::area, LookedUpArea::relation)
                .containsExactly(tuple(berlinArea, AreaRelation.CONTAINS), tuple(hamburgArea, AreaRelation.NEARBY));
    }

    /** US-202 AC5 and #72 criterion 3: no containing area, so the nearest area is returned as such. */
    @Test
    void given_no_containing_candidate_when_selecting_then_the_nearest_area_is_returned_as_nearest() {
        AreaLookupResult result = BoundaryRule.select(
                List.of(outside(berlin(KEY_1, DECENTRALISED), 6.0), outside(berlin(KEY_2, DECENTRALISED), 2.5)));

        assertThat(result.kind()).isEqualTo(LookupResultKind.NEAREST);
        assertThat(result.boundary()).isFalse();
        assertThat(relations(result)).containsExactly(tuple(KEY_2, AreaRelation.NEAREST));
    }

    @Test
    void given_two_equally_near_areas_when_selecting_then_the_smallest_key_is_the_nearest() {
        AreaLookupResult result = BoundaryRule.select(
                List.of(outside(berlin(KEY_2, DECENTRALISED), 4.0), outside(berlin(KEY_1, DECENTRALISED), 4.0)));

        assertThat(relations(result)).containsExactly(tuple(KEY_1, AreaRelation.NEAREST));
    }

    @Test
    void given_two_areas_whose_distances_differ_by_less_than_a_centimetre_when_selecting_then_it_is_a_tie() {
        AreaLookupResult result = BoundaryRule.select(
                List.of(outside(berlin(KEY_2, DECENTRALISED), 5.001), outside(berlin(KEY_1, DECENTRALISED), 5.004)));

        assertThat(relations(result)).containsExactly(tuple(KEY_1, AreaRelation.NEAREST));
    }

    @Test
    void given_two_areas_whose_distances_differ_by_two_centimetres_when_selecting_then_the_nearer_one_wins() {
        AreaLookupResult result = BoundaryRule.select(
                List.of(outside(berlin(KEY_1, DECENTRALISED), 5.02), outside(berlin(KEY_2, DECENTRALISED), 5.0)));

        assertThat(relations(result)).containsExactly(tuple(KEY_2, AreaRelation.NEAREST));
    }

    /** US-202 AC5: further distinct categories within the tolerance are shown as in AC3. */
    @Test
    void given_a_nearest_area_and_a_further_category_when_selecting_then_it_is_nearest_with_boundary() {
        AreaLookupResult result = BoundaryRule.select(List.of(
                outside(berlin(KEY_1, DECENTRALISED), 2.0),
                outside(berlin(KEY_2, DECENTRALISED), 3.0),
                outside(berlin(KEY_3, PLANNED), 6.0)));

        assertThat(result.kind()).isEqualTo(LookupResultKind.NEAREST);
        assertThat(result.boundary()).isTrue();
        assertThat(relations(result))
                .containsExactly(tuple(KEY_1, AreaRelation.NEAREST), tuple(KEY_3, AreaRelation.NEARBY));
    }

    @Test
    void given_a_containing_area_whose_statements_all_say_no_information_when_selecting_then_it_is_inside() {
        HeatSupplyArea withoutInformation = berlin(KEY_1, HeatSupplyCategory.NO_INFORMATION);

        AreaLookupResult result = BoundaryRule.select(List.of(contained(withoutInformation)));

        assertThat(result.kind()).isEqualTo(LookupResultKind.INSIDE);
        assertThat(result.areas()).extracting(LookedUpArea::area).containsExactly(withoutInformation);
    }

    @Test
    void given_the_same_candidates_in_any_order_when_selecting_then_the_result_is_the_same() {
        List<AreaCandidate> candidates = List.of(
                contained(berlin(KEY_3, DECENTRALISED)),
                contained(berlin(KEY_4, PLANNED)),
                outside(berlin(KEY_1, PLANNED), 4.0),
                outside(berlin(KEY_2, EXISTING), 4.0));
        AreaLookupResult expected = BoundaryRule.select(candidates);

        Random random = new Random(72);
        for (int i = 0; i < 20; i++) {
            List<AreaCandidate> shuffled = new ArrayList<>(candidates);
            Collections.shuffle(shuffled, random);

            assertThat(BoundaryRule.select(shuffled)).as("order %s", shuffled).isEqualTo(expected);
        }
        assertThat(relations(expected))
                .containsExactly(
                        tuple(KEY_3, AreaRelation.CONTAINS),
                        tuple(KEY_4, AreaRelation.NEARBY),
                        tuple(KEY_2, AreaRelation.NEARBY));
    }

    private static AreaCandidate contained(HeatSupplyArea area) {
        return new AreaCandidate(area, true, 0.0);
    }

    private static AreaCandidate outside(HeatSupplyArea area, double distanceMetres) {
        return new AreaCandidate(area, false, distanceMetres);
    }

    private static List<Tuple> relations(AreaLookupResult result) {
        return result.areas().stream()
                .map(area -> tuple(area.area().sourceRef().areaKey(), area.relation()))
                .toList();
    }
}
