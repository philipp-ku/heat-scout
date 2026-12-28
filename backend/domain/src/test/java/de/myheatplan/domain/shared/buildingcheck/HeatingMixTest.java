package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** How the buildings of one area are heated today (#110, US-304, ADR-0015). */
class HeatingMixTest {

    private static final HeatingShares SHARES = new HeatingShares(0, 21, 0, 78, 1);
    private static final HeatingShares ALL_UNKNOWN = new HeatingShares(0, 0, 0, 0, 100);

    @Test
    void given_shares_when_created_then_they_are_kept_and_it_has_a_value() {
        HeatingMix mix = new HeatingMix(Optional.of(SHARES));

        assertThat(mix.shares()).contains(SHARES);
        assertThat(mix.hasValue()).isTrue();
    }

    /** #110 criterion 2. */
    @Test
    void given_no_shares_when_created_then_it_has_no_value() {
        HeatingMix missing = new HeatingMix(Optional.empty());

        assertThat(missing.shares()).isEmpty();
        assertThat(missing.hasValue()).isFalse();
    }

    /** "Unknown" is a statement of the source about the buildings, so it is a value and not missing information. */
    @Test
    void given_100_percent_unknown_when_asked_for_a_value_then_it_has_one() {
        HeatingMix unknown = new HeatingMix(Optional.of(ALL_UNKNOWN));

        assertThat(unknown.hasValue()).isTrue();
        assertThat(unknown).isNotEqualTo(new HeatingMix(Optional.empty()));
    }

    @Test
    void given_a_fact_with_and_without_shares_when_asked_for_the_kind_then_it_is_heating_mix() {
        BuildingCheckFact withShares = new HeatingMix(Optional.of(SHARES));
        BuildingCheckFact withoutShares = new HeatingMix(Optional.empty());

        assertThat(withShares.kind()).isEqualTo(BuildingCheckKind.HEATING_MIX);
        assertThat(withoutShares.kind()).isEqualTo(BuildingCheckKind.HEATING_MIX);
    }

    @Test
    void given_null_shares_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HeatingMix(null));
    }
}
