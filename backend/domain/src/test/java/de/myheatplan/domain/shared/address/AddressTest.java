package de.myheatplan.domain.shared.address;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.heatsupply.City;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Unit test of an address of the address index (#69, US-201): street, house number, optional suffix, postcode,
 * district and borough as read from the official address data (ADR-0003). Real values of DS-BER-02:
 * Rathausstraße 15, 10178 Berlin, district Mitte, borough Mitte, {@code adr_ident} 0000144008.
 */
class AddressTest {

    private static final String SOURCE_KEY = "0000144008";
    private static final String STREET = "Rathausstraße";
    private static final int HOUSE_NUMBER = 15;
    private static final String POSTCODE = "10178";
    private static final String DISTRICT = "Mitte";
    private static final String BOROUGH = "Mitte";

    // --- valid address ---

    @Test
    void given_all_values_of_a_real_berlin_address_when_created_then_it_keeps_them() {
        Address address = new Address(
                City.BERLIN, SOURCE_KEY, STREET, HOUSE_NUMBER, Optional.empty(), POSTCODE, DISTRICT, BOROUGH);

        assertThat(address.city()).isEqualTo(City.BERLIN);
        assertThat(address.sourceKey()).isEqualTo(SOURCE_KEY);
        assertThat(address.street()).isEqualTo(STREET);
        assertThat(address.houseNumber()).isEqualTo(HOUSE_NUMBER);
        assertThat(address.houseNumberSuffix()).isEmpty();
        assertThat(address.postcode()).isEqualTo(POSTCODE);
        assertThat(address.district()).isEqualTo(DISTRICT);
        assertThat(address.borough()).isEqualTo(BOROUGH);
    }

    @Test
    void given_an_upper_case_suffix_when_created_then_it_is_kept() {
        assertThat(withSuffix(Optional.of("A")).houseNumberSuffix()).contains("A");
    }

    // --- suffix normalisation ---

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_suffix_when_created_then_the_suffix_is_empty(String blank) {
        assertThat(withSuffix(Optional.of(blank)).houseNumberSuffix()).isEmpty();
    }

    @Test
    void given_a_lower_case_suffix_when_created_then_it_is_upper_cased() {
        assertThat(withSuffix(Optional.of("a")).houseNumberSuffix()).contains("A");
    }

    @Test
    void given_a_null_suffix_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> withSuffix(null));
    }

    // --- street, district, borough ---

    @Test
    void given_a_null_street_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new Address(
                        City.BERLIN, SOURCE_KEY, null, HOUSE_NUMBER, Optional.empty(), POSTCODE, DISTRICT, BOROUGH));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_street_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Address(
                        City.BERLIN, SOURCE_KEY, blank, HOUSE_NUMBER, Optional.empty(), POSTCODE, DISTRICT, BOROUGH));
    }

    @Test
    void given_a_null_district_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new Address(
                        City.BERLIN, SOURCE_KEY, STREET, HOUSE_NUMBER, Optional.empty(), POSTCODE, null, BOROUGH));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_district_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Address(
                        City.BERLIN, SOURCE_KEY, STREET, HOUSE_NUMBER, Optional.empty(), POSTCODE, blank, BOROUGH));
    }

    @Test
    void given_a_null_borough_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new Address(
                        City.BERLIN, SOURCE_KEY, STREET, HOUSE_NUMBER, Optional.empty(), POSTCODE, DISTRICT, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_borough_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Address(
                        City.BERLIN, SOURCE_KEY, STREET, HOUSE_NUMBER, Optional.empty(), POSTCODE, DISTRICT, blank));
    }

    // --- house number ---

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void given_a_house_number_of_zero_or_less_when_created_then_it_fails(int houseNumber) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Address(
                        City.BERLIN, SOURCE_KEY, STREET, houseNumber, Optional.empty(), POSTCODE, DISTRICT, BOROUGH));
    }

    @Test
    void given_house_number_one_when_created_then_it_is_valid() {
        Address address =
                new Address(City.BERLIN, SOURCE_KEY, STREET, 1, Optional.empty(), POSTCODE, DISTRICT, BOROUGH);

        assertThat(address.houseNumber()).isEqualTo(1);
    }

    // --- postcode ---

    @ParameterizedTest
    @ValueSource(strings = {"", "1017", "101780", "1017a", "10 78"})
    void given_a_postcode_that_is_not_five_digits_when_created_then_it_fails(String postcode) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Address(
                        City.BERLIN, SOURCE_KEY, STREET, HOUSE_NUMBER, Optional.empty(), postcode, DISTRICT, BOROUGH));
    }

    @Test
    void given_a_null_postcode_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new Address(
                        City.BERLIN, SOURCE_KEY, STREET, HOUSE_NUMBER, Optional.empty(), null, DISTRICT, BOROUGH));
    }

    @Test
    void given_a_brandenburg_postcode_of_a_berlin_address_when_created_then_it_is_valid() {
        Address address = new Address(
                City.BERLIN, SOURCE_KEY, STREET, HOUSE_NUMBER, Optional.empty(), "15569", DISTRICT, BOROUGH);

        assertThat(address.postcode()).isEqualTo("15569");
    }

    private static Address withSuffix(Optional<String> suffix) {
        return new Address(City.BERLIN, "0000000002", "Werderstraße", 20, suffix, "13587", "Hakenfelde", "Spandau");
    }
}
