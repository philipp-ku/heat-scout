package de.myheatplan.usecases.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Settings of the address search (#71, decisions 1 and 2): trigram similarity threshold between 0.1 and 1.0, result
 * limit between 1 and 20. Candidate pool size (#84, decision 3): from the result limit to 200.
 */
class SearchAddressSettingsTest {

    @ParameterizedTest(name = "threshold {0}")
    @ValueSource(doubles = {0.1, 0.5, 1.0})
    void given_a_threshold_between_0_1_and_1_when_created_then_it_is_accepted(double threshold) {
        assertThat(new SearchAddressSettings(threshold, 10, 50).similarityThreshold())
                .isEqualTo(threshold);
    }

    @ParameterizedTest(name = "threshold {0}")
    @ValueSource(doubles = {0.09, 1.01, 0.0, -0.5, Double.NaN, Double.POSITIVE_INFINITY})
    void given_a_threshold_outside_0_1_to_1_or_not_finite_when_created_then_it_is_rejected(double threshold) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SearchAddressSettings(threshold, 10, 50));
    }

    @ParameterizedTest(name = "limit {0}")
    @ValueSource(ints = {1, 10, 20})
    void given_a_limit_between_1_and_20_when_created_then_it_is_accepted(int limit) {
        assertThat(new SearchAddressSettings(0.5, limit, 50).limit()).isEqualTo(limit);
    }

    @ParameterizedTest(name = "limit {0}")
    @ValueSource(ints = {0, 21, -1})
    void given_a_limit_outside_1_to_20_when_created_then_it_is_rejected(int limit) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SearchAddressSettings(0.5, limit, 50));
    }

    @ParameterizedTest(name = "limit 20, pool {0}")
    @ValueSource(ints = {20, 50, 200})
    void given_a_pool_size_from_the_limit_to_200_when_created_then_it_is_accepted(int poolSize) {
        assertThat(new SearchAddressSettings(0.5, 20, poolSize).candidatePoolSize())
                .isEqualTo(poolSize);
    }

    @ParameterizedTest(name = "limit 20, pool {0}")
    @ValueSource(ints = {19, 0, 201})
    void given_a_pool_size_below_the_limit_or_above_200_when_created_then_it_is_rejected(int poolSize) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SearchAddressSettings(0.5, 20, poolSize));
    }
}
