package de.myheatplan.domain.search;

import static de.myheatplan.domain.search.SearchTestAddresses.BERLIN_POINT;
import static de.myheatplan.domain.search.SearchTestAddresses.berlin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.address.Address;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** An address found by the search with its location and its trigram similarity to the query (#71). */
class AddressMatchTest {

    private static final Address TORSTRASSE_1 = berlin("Torstraße", 1, "10119");

    @Test
    void given_valid_values_when_created_then_they_are_kept() {
        AddressMatch match = new AddressMatch(TORSTRASSE_1, BERLIN_POINT, 0.75);

        assertThat(match.address()).isEqualTo(TORSTRASSE_1);
        assertThat(match.location()).isEqualTo(BERLIN_POINT);
        assertThat(match.similarity()).isEqualTo(0.75);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, 1.0})
    void given_a_similarity_of_zero_or_one_when_created_then_it_is_accepted(double similarity) {
        assertThat(new AddressMatch(TORSTRASSE_1, BERLIN_POINT, similarity).similarity())
                .isEqualTo(similarity);
    }

    @Test
    void given_no_address_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new AddressMatch(null, BERLIN_POINT, 1.0));
    }

    @Test
    void given_no_location_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new AddressMatch(TORSTRASSE_1, null, 1.0));
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, -0.01, 1.01, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void given_a_similarity_outside_zero_to_one_or_not_finite_when_created_then_it_is_rejected(double similarity) {
        assertThatIllegalArgumentException().isThrownBy(() -> new AddressMatch(TORSTRASSE_1, BERLIN_POINT, similarity));
    }
}
