package de.heatscout.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The shares of the buildings of one area per heating type (#110, US-304): each 0 to 100, together exactly 100. */
class HeatingSharesTest {

    @Test
    void given_five_different_shares_with_the_sum_100_when_created_then_each_is_kept() {
        HeatingShares shares = new HeatingShares(35, 21, 4, 30, 10);

        assertThat(shares.heatNetworkPercent()).isEqualTo(35);
        assertThat(shares.electricPercent()).isEqualTo(21);
        assertThat(shares.biogenicPercent()).isEqualTo(4);
        assertThat(shares.fossilPercent()).isEqualTo(30);
        assertThat(shares.unknownPercent()).isEqualTo(10);
    }

    @ParameterizedTest(name = "{0}, {1}, {2}, {3}, {4}")
    @CsvSource({"100, 0, 0, 0, 0", "0, 100, 0, 0, 0", "0, 0, 100, 0, 0", "0, 0, 0, 100, 0", "0, 0, 0, 0, 100"})
    void given_one_share_of_100_when_created_then_it_is_valid(
            int heatNetwork, int electric, int biogenic, int fossil, int unknown) {
        assertThatCode(() -> new HeatingShares(heatNetwork, electric, biogenic, fossil, unknown))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest(name = "sum {5}")
    @CsvSource({"0, 0, 0, 0, 0, 0", "0, 21, 0, 77, 1, 99", "0, 21, 0, 79, 1, 101", "100, 100, 100, 100, 100, 500"})
    void given_shares_with_another_sum_than_100_when_created_then_it_fails_and_names_the_sum(
            int heatNetwork, int electric, int biogenic, int fossil, int unknown, int sum) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HeatingShares(heatNetwork, electric, biogenic, fossil, unknown))
                .withMessageContaining(String.valueOf(sum));
    }

    /** The other shares make up for the wrong one, so the sum alone does not reveal it. */
    @ParameterizedTest(name = "{0}, {1}, {2}, {3}, {4}")
    @CsvSource({
        "-1, 101, 0, 0, 0",
        "101, -1, 0, 0, 0",
        "-1, 50, 51, 0, 0",
        "50, -1, 51, 0, 0",
        "50, 51, -1, 0, 0",
        "50, 51, 0, -1, 0",
        "50, 51, 0, 0, -1"
    })
    void given_a_share_outside_0_to_100_and_the_sum_100_when_created_then_it_fails(
            int heatNetwork, int electric, int biogenic, int fossil, int unknown) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HeatingShares(heatNetwork, electric, biogenic, fossil, unknown));
    }
}
