package de.heatscout.usecases.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Settings of the address search (#71, decisions 1 and 2): trigram similarity threshold between 0.1 and 1.0, result
 * limit between 1 and 20.
 */
class SearchAddressSettingsTest {

    @ParameterizedTest(name = "threshold {0}")
    @ValueSource(doubles = {0.1, 0.5, 1.0})
    void given_a_threshold_between_0_1_and_1_when_created_then_it_is_accepted(double threshold) {
        assertThat(new SearchAddressSettings(threshold, 10).similarityThreshold())
                .isEqualTo(threshold);
    }

    @ParameterizedTest(name = "threshold {0}")
    @ValueSource(doubles = {0.09, 1.01, 0.0, -0.5, Double.NaN, Double.POSITIVE_INFINITY})
    void given_a_threshold_outside_0_1_to_1_or_not_finite_when_created_then_it_is_rejected(double threshold) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SearchAddressSettings(threshold, 10));
    }

    @ParameterizedTest(name = "limit {0}")
    @ValueSource(ints = {1, 10, 20})
    void given_a_limit_between_1_and_20_when_created_then_it_is_accepted(int limit) {
        assertThat(new SearchAddressSettings(0.5, limit).limit()).isEqualTo(limit);
    }

    @ParameterizedTest(name = "limit {0}")
    @ValueSource(ints = {0, 21, -1})
    void given_a_limit_outside_1_to_20_when_created_then_it_is_rejected(int limit) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SearchAddressSettings(0.5, limit));
    }
}
