package de.myheatplan.domain.search;

import static de.myheatplan.domain.search.SearchTestAddresses.BERLIN_POINT;
import static de.myheatplan.domain.search.SearchTestAddresses.berlin;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.address.Address;
import org.junit.jupiter.api.Test;

/** An address of the address index with its location (#123 criterion 1). */
class LocatedAddressTest {

    private static final Address TORSTRASSE_1 = berlin("Torstraße", 1, "10119");

    @Test
    void given_an_address_and_a_location_when_created_then_they_are_kept() {
        LocatedAddress located = new LocatedAddress(TORSTRASSE_1, BERLIN_POINT);

        assertThat(located.address()).isEqualTo(TORSTRASSE_1);
        assertThat(located.location()).isEqualTo(BERLIN_POINT);
    }

    @Test
    void given_no_address_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new LocatedAddress(null, BERLIN_POINT));
    }

    @Test
    void given_no_location_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new LocatedAddress(TORSTRASSE_1, null));
    }
}
