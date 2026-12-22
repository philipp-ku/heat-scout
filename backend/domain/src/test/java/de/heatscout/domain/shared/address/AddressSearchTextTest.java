package de.heatscout.domain.shared.address;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.heatscout.domain.shared.heatsupply.City;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Unit test of the one normalisation of address texts (#69, US-201) that the import uses for the search column
 * and the search query of #71 uses for the user input: lower case, {@code ß} to {@code ss}, umlauts to
 * {@code ae/oe/ue}, {@code straße/strasse/str./str} to {@code str}, punctuation to spaces, collapsed whitespace,
 * house number and suffix joined. Since #71 (decision 4 as amended) the search text of an address ends with the
 * normalised display name of its city.
 */
class AddressSearchTextTest {

    // --- normalize: case ---

    @Test
    void given_mixed_case_when_normalized_then_it_is_lower_case() {
        assertThat(AddressSearchText.normalize("Unter den LINDEN")).isEqualTo("unter den linden");
    }

    // --- normalize: ß and umlauts ---

    @Test
    void given_a_sharp_s_when_normalized_then_it_becomes_ss() {
        assertThat(AddressSearchText.normalize("Weißenseer Weg")).isEqualTo("weissenseer weg");
    }

    @Test
    void given_lower_case_umlauts_when_normalized_then_they_become_ae_oe_ue() {
        assertThat(AddressSearchText.normalize("Bärenweg Köpenicker Müggelseedamm"))
                .isEqualTo("baerenweg koepenicker mueggelseedamm");
    }

    @Test
    void given_upper_case_umlauts_when_normalized_then_they_become_ae_oe_ue() {
        assertThat(AddressSearchText.normalize("Ährenweg Ölmühlenweg Überseering"))
                .isEqualTo("aehrenweg oelmuehlenweg ueberseering");
    }

    // --- normalize: street abbreviations ---

    @ParameterizedTest
    @ValueSource(strings = {"Hauptstraße 1", "Hauptstrasse 1", "Hauptstr. 1", "Hauptstr 1", "HAUPTSTRASSE 1"})
    void given_any_spelling_of_strasse_when_normalized_then_all_give_the_same_text(String input) {
        assertThat(AddressSearchText.normalize(input)).isEqualTo("hauptstr 1");
    }

    @Test
    void given_strasse_as_a_word_of_its_own_when_normalized_then_it_becomes_str() {
        assertThat(AddressSearchText.normalize("Straße des 17. Juni 100")).isEqualTo("str des 17 juni 100");
    }

    @Test
    void given_a_street_name_that_only_starts_with_str_when_normalized_then_it_is_unchanged() {
        assertThat(AddressSearchText.normalize("Strausberger Platz 1")).isEqualTo("strausberger platz 1");
    }

    // --- normalize: house number and suffix ---

    @ParameterizedTest
    @ValueSource(strings = {"Unter den Linden 12 a", "Unter den Linden 12a", "Unter den Linden 12A"})
    void given_a_house_number_with_a_suffix_in_any_notation_when_normalized_then_number_and_suffix_are_joined(
            String input) {
        assertThat(AddressSearchText.normalize(input)).isEqualTo("unter den linden 12a");
    }

    // --- normalize: whitespace and punctuation ---

    @Test
    void given_extra_whitespace_when_normalized_then_it_is_collapsed_and_trimmed() {
        assertThat(AddressSearchText.normalize("  Alt   Moabit \t 10  ")).isEqualTo("alt moabit 10");
    }

    @Test
    void given_punctuation_when_normalized_then_it_becomes_spaces() {
        assertThat(AddressSearchText.normalize("Alt-Moabit, 10; Berlin/Mitte")).isEqualTo("alt moabit 10 berlin mitte");
    }

    // --- normalize: empty input ---

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t\n"})
    void given_empty_or_blank_input_when_normalized_then_it_is_rejected(String input) {
        assertThatIllegalArgumentException().isThrownBy(() -> AddressSearchText.normalize(input));
    }

    @Test
    void given_null_input_when_normalized_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> AddressSearchText.normalize(null));
    }

    // --- of: search text of a stored address ---

    @Test
    void
            given_an_address_without_suffix_when_building_its_search_text_then_it_is_street_number_postcode_district_city() {
        Address rathausstrasse15 = new Address(
                City.BERLIN, "0000144008", "Rathausstraße", 15, Optional.empty(), "10178", "Mitte", "Mitte");

        assertThat(AddressSearchText.of(rathausstrasse15)).isEqualTo("rathausstr 15 10178 mitte berlin");
    }

    @Test
    void given_an_address_with_suffix_when_building_its_search_text_then_the_suffix_is_joined_to_the_number() {
        Address werderstrasse20a = new Address(
                City.BERLIN, "0000000002", "Werderstraße", 20, Optional.of("A"), "13587", "Hakenfelde", "Spandau");

        assertThat(AddressSearchText.of(werderstrasse20a)).isEqualTo("werderstr 20a 13587 hakenfelde berlin");
    }

    @Test
    void given_a_Hamburg_address_when_building_its_search_text_then_it_ends_with_the_normalised_city_name() {
        Address rathausmarkt1 = new Address(
                City.HAMBURG,
                "02;1;01;102;0102;R0530;1",
                "Rathausmarkt",
                1,
                Optional.empty(),
                "20095",
                "Hamburg-Altstadt",
                "Hamburg-Mitte");

        assertThat(AddressSearchText.of(rathausmarkt1)).isEqualTo("rathausmarkt 1 20095 hamburg altstadt hamburg");
    }

    @Test
    void given_an_address_of_each_city_when_building_its_search_text_then_it_ends_with_the_normalised_display_name() {
        for (City city : City.values()) {
            Address address = new Address(city, "1", "Teststraße", 7, Optional.empty(), "10115", "Mitte", "Mitte");

            assertThat(AddressSearchText.of(address))
                    .as("search text of an address in %s", city)
                    .endsWith(" " + AddressSearchText.normalize(city.displayName()));
        }
    }

    @Test
    void given_an_address_when_building_its_search_text_then_it_equals_the_normalized_user_input_of_that_address() {
        Address address = new Address(
                City.BERLIN, "0000000002", "Werderstraße", 20, Optional.of("A"), "13587", "Hakenfelde", "Spandau");

        assertThat(AddressSearchText.of(address))
                .isEqualTo(AddressSearchText.normalize("Werderstr. 20 a, 13587 Hakenfelde, Berlin"));
    }

    @Test
    void given_a_null_address_when_building_its_search_text_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> AddressSearchText.of(null));
    }
}
