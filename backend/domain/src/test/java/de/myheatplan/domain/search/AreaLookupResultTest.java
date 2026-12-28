package de.myheatplan.domain.search;

import static de.myheatplan.domain.search.SearchTestAreas.berlin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Result of a lookup (#72, decision 3, response shape A): {@code NO_INFORMATION} if and only if there is no area,
 * the relation of the first area matches the kind, and {@code boundary} if and only if there is a {@code NEARBY}
 * area.
 */
class AreaLookupResultTest {

    private static final LookedUpArea CONTAINS =
            lookedUp("0011000011000001", HeatSupplyCategory.DECENTRALISED, AreaRelation.CONTAINS);
    private static final LookedUpArea NEAREST =
            lookedUp("0011000011000002", HeatSupplyCategory.DECENTRALISED, AreaRelation.NEAREST);
    private static final LookedUpArea NEARBY =
            lookedUp("0011000011000003", HeatSupplyCategory.HEAT_NETWORK_PLANNED, AreaRelation.NEARBY);

    @Test
    void given_no_area_when_asking_for_no_information_then_the_kind_is_no_information_without_boundary_and_areas() {
        AreaLookupResult result = AreaLookupResult.noInformation();

        assertThat(result.kind()).isEqualTo(LookupResultKind.NO_INFORMATION);
        assertThat(result.boundary()).isFalse();
        assertThat(result.areas()).isEmpty();
    }

    @Test
    void given_a_containing_area_and_a_nearby_area_when_created_as_inside_with_boundary_then_it_is_valid() {
        AreaLookupResult result = new AreaLookupResult(LookupResultKind.INSIDE, true, List.of(CONTAINS, NEARBY));

        assertThat(result.kind()).isEqualTo(LookupResultKind.INSIDE);
        assertThat(result.boundary()).isTrue();
        assertThat(result.areas()).containsExactly(CONTAINS, NEARBY);
    }

    @Test
    void given_a_nearest_area_when_created_as_nearest_without_boundary_then_it_is_valid() {
        AreaLookupResult result = new AreaLookupResult(LookupResultKind.NEAREST, false, List.of(NEAREST));

        assertThat(result.areas()).containsExactly(NEAREST);
    }

    @Test
    void given_no_information_with_an_area_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AreaLookupResult(LookupResultKind.NO_INFORMATION, false, List.of(NEAREST)));
    }

    @Test
    void given_inside_without_areas_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AreaLookupResult(LookupResultKind.INSIDE, false, List.of()));
    }

    @Test
    void given_nearest_without_areas_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AreaLookupResult(LookupResultKind.NEAREST, false, List.of()));
    }

    @Test
    void given_inside_whose_first_area_is_the_nearest_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AreaLookupResult(LookupResultKind.INSIDE, false, List.of(NEAREST)));
    }

    @Test
    void given_nearest_whose_first_area_contains_the_location_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AreaLookupResult(LookupResultKind.NEAREST, false, List.of(CONTAINS)));
    }

    @Test
    void given_a_first_area_that_is_only_nearby_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AreaLookupResult(LookupResultKind.INSIDE, true, List.of(NEARBY, CONTAINS)));
    }

    @Test
    void given_a_boundary_flag_without_a_nearby_area_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AreaLookupResult(LookupResultKind.INSIDE, true, List.of(CONTAINS)));
    }

    @Test
    void given_a_nearby_area_without_the_boundary_flag_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AreaLookupResult(LookupResultKind.NEAREST, false, List.of(NEAREST, NEARBY)));
    }

    @Test
    void given_no_information_with_the_boundary_flag_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AreaLookupResult(LookupResultKind.NO_INFORMATION, true, List.of()));
    }

    @Test
    void given_a_null_kind_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new AreaLookupResult(null, false, List.of()));
    }

    @Test
    void given_null_areas_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new AreaLookupResult(LookupResultKind.NO_INFORMATION, false, null));
    }

    private static LookedUpArea lookedUp(String areaKey, HeatSupplyCategory category, AreaRelation relation) {
        return new LookedUpArea(berlin(areaKey, category), relation, List.of());
    }
}
