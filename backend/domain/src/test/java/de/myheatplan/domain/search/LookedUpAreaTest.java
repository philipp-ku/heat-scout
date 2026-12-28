package de.myheatplan.domain.search;

import static de.myheatplan.domain.search.SearchTestAreas.hamburg;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** An area of a lookup result with its relation to the location and its uncovered years (#72). */
class LookedUpAreaTest {

    private static final HeatSupplyArea AREA = hamburg("4711", HeatSupplyCategory.HEAT_NETWORK_PLANNED);

    @Test
    void given_a_mutable_list_of_uncovered_years_when_created_then_later_changes_do_not_affect_the_area() {
        List<Year> years = new ArrayList<>(List.of(Year.of(2025), Year.of(2030)));

        LookedUpArea lookedUp = new LookedUpArea(AREA, AreaRelation.CONTAINS, years);
        years.add(Year.of(2045));

        assertThat(lookedUp.uncoveredYears()).containsExactly(Year.of(2025), Year.of(2030));
    }

    @Test
    void given_a_looked_up_area_when_changing_its_uncovered_years_then_it_is_rejected() {
        LookedUpArea lookedUp = new LookedUpArea(AREA, AreaRelation.NEAREST, List.of(Year.of(2025)));

        assertThatThrownBy(() -> lookedUp.uncoveredYears().add(Year.of(2030)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void given_a_null_area_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new LookedUpArea(null, AreaRelation.CONTAINS, List.of()));
    }

    @Test
    void given_a_null_relation_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new LookedUpArea(AREA, null, List.of()));
    }

    @Test
    void given_null_uncovered_years_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new LookedUpArea(AREA, AreaRelation.CONTAINS, null));
    }
}
