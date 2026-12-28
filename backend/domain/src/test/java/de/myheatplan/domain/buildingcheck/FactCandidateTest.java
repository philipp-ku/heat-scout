package de.myheatplan.domain.buildingcheck;

import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.HAMBURG_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.groundSource;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.groundSourceWithoutValue;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Candidate fact of a building check lookup (#104): validation of key, containment flag and metric distance. */
class FactCandidateTest {

    private static final BuildingCheckFact FACT = groundSource(64);
    private static final String KEY = "4711";

    @Test
    void given_an_area_outside_the_location_with_a_finite_distance_when_created_then_all_values_are_kept() {
        FactCandidate candidate = new FactCandidate(FACT, KEY, false, 4.2, HAMBURG_SOURCE);

        assertThat(candidate.fact()).isEqualTo(FACT);
        assertThat(candidate.areaKey()).isEqualTo(KEY);
        assertThat(candidate.containsLocation()).isFalse();
        assertThat(candidate.distanceMetres()).isEqualTo(4.2);
        assertThat(candidate.source()).isEqualTo(HAMBURG_SOURCE);
    }

    @Test
    void given_an_area_containing_the_location_at_distance_zero_when_created_then_it_is_valid() {
        FactCandidate candidate = new FactCandidate(FACT, KEY, true, 0.0, HAMBURG_SOURCE);

        assertThat(candidate.containsLocation()).isTrue();
        assertThat(candidate.distanceMetres()).isZero();
    }

    /** The rule needs the areas without a value, because they must not be replaced by a neighbour. */
    @Test
    void given_a_fact_without_a_value_when_created_then_it_is_valid() {
        FactCandidate candidate = new FactCandidate(groundSourceWithoutValue(), KEY, true, 0.0, HAMBURG_SOURCE);

        assertThat(candidate.fact()).isEqualTo(groundSourceWithoutValue());
    }

    @Test
    void given_a_null_fact_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new FactCandidate(null, KEY, false, 1.0, HAMBURG_SOURCE));
    }

    @Test
    void given_a_null_area_key_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new FactCandidate(FACT, null, false, 1.0, HAMBURG_SOURCE));
    }

    @Test
    void given_a_null_source_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new FactCandidate(FACT, KEY, false, 1.0, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_area_key_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new FactCandidate(FACT, blank, false, 1.0, HAMBURG_SOURCE));
    }

    @ParameterizedTest(name = "distance {0}")
    @ValueSource(doubles = {-0.01, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_a_negative_or_non_finite_distance_when_created_then_it_fails(double distance) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new FactCandidate(FACT, KEY, false, distance, HAMBURG_SOURCE));
    }

    @Test
    void given_an_area_containing_the_location_with_a_distance_above_zero_when_created_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new FactCandidate(FACT, KEY, true, 0.5, HAMBURG_SOURCE));
    }
}
