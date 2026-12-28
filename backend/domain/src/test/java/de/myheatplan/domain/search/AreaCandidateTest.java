package de.myheatplan.domain.search;

import static de.myheatplan.domain.search.SearchTestAreas.berlin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Candidate area of a lookup (#72, Q-005): validation of the containment flag and the metric distance. */
class AreaCandidateTest {

    private static final HeatSupplyArea AREA = berlin("0011000011000001", HeatSupplyCategory.DECENTRALISED);

    @Test
    void given_an_area_outside_the_location_with_a_finite_distance_when_created_then_all_values_are_kept() {
        AreaCandidate candidate = new AreaCandidate(AREA, false, 4.2);

        assertThat(candidate.area()).isEqualTo(AREA);
        assertThat(candidate.containsLocation()).isFalse();
        assertThat(candidate.distanceMetres()).isEqualTo(4.2);
    }

    @Test
    void given_an_area_containing_the_location_at_distance_zero_when_created_then_it_is_valid() {
        AreaCandidate candidate = new AreaCandidate(AREA, true, 0.0);

        assertThat(candidate.containsLocation()).isTrue();
        assertThat(candidate.distanceMetres()).isZero();
    }

    @Test
    void given_a_null_area_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new AreaCandidate(null, false, 1.0));
    }

    @ParameterizedTest(name = "distance {0}")
    @ValueSource(doubles = {-0.01, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_a_negative_or_non_finite_distance_when_created_then_it_fails(double distance) {
        assertThatIllegalArgumentException().isThrownBy(() -> new AreaCandidate(AREA, false, distance));
    }

    @Test
    void given_an_area_containing_the_location_with_a_distance_above_zero_when_created_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new AreaCandidate(AREA, true, 0.5));
    }
}
