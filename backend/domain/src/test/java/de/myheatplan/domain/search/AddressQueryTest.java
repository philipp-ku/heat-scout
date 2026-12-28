package de.myheatplan.domain.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.address.AddressSearchText;
import de.myheatplan.domain.shared.heatsupply.City;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Search input of the address search (#71, decisions 4 as changed on 2026-12-22, 5 and 6): the text is normalised
 * exactly like the search text of a stored address; every whole word that equals the normalised display name of a
 * {@link City} is removed from the text and collected as a city filter; five-digit tokens are collected as postcodes
 * for the coverage check; a house number token is recognised; the text after the removal of city words must have 3 to
 * 100 characters. The input is personal data, so neither exception messages nor {@code toString} contain it (NFR-001,
 * NFR-002).
 */
class AddressQueryTest {

    // --- normalisation like AddressSearchText ---

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Müllerstraße 5",
                "Muellerstrasse 5",
                "Müllerstr. 5",
                "  MÜLLERSTR   5 ",
                "Weißenseer Weg 12 a, 13088 Weißensee",
                "Straße des 17. Juni 135"
            })
    void given_any_input_when_parsed_then_the_text_is_normalised_like_the_stored_search_text(String input) {
        AddressQuery query = AddressQuery.parse(input);

        assertThat(query.text()).isEqualTo(AddressSearchText.normalize(input));
    }

    @Test
    void given_umlauts_sharp_s_and_strasse_when_parsed_then_they_are_transliterated_and_abbreviated() {
        assertThat(AddressQuery.parse("Weißenseer Straße 12 a").text()).isEqualTo("weissenseer str 12a");
    }

    // --- city words: removed from the text and collected as a city filter (decision 4, 2026-12-22) ---

    @Test
    void given_a_trailing_city_word_when_parsed_then_it_is_removed_from_the_text_and_becomes_the_city_filter() {
        AddressQuery query = AddressQuery.parse("Unter den Linden 1 Berlin");

        assertThat(query.text()).isEqualTo("unter den linden 1");
        assertThat(query.cities()).containsExactly(City.BERLIN);
    }

    @Test
    void given_the_city_word_first_when_parsed_then_it_is_removed_from_the_text_and_becomes_the_city_filter() {
        AddressQuery query = AddressQuery.parse("Hamburg Jungfernstieg 1");

        assertThat(query.text()).isEqualTo("jungfernstieg 1");
        assertThat(query.cities()).containsExactly(City.HAMBURG);
    }

    @ParameterizedTest
    @ValueSource(strings = {"BERLIN Unter den Linden 1", "Unter den Linden 1, Berlin", "Berlin, Unter den Linden 1"})
    void given_the_city_word_in_upper_case_or_with_punctuation_when_parsed_then_it_is_recognised(String input) {
        AddressQuery query = AddressQuery.parse(input);

        assertThat(query.text()).isEqualTo("unter den linden 1");
        assertThat(query.cities()).containsExactly(City.BERLIN);
    }

    @Test
    void given_a_city_word_in_the_middle_when_parsed_then_the_remaining_words_are_joined_by_single_spaces() {
        AddressQuery query = AddressQuery.parse("Torstraße Hamburg 1");

        assertThat(query.text()).isEqualTo("torstr 1");
        assertThat(query.cities()).containsExactly(City.HAMBURG);
    }

    @Test
    void given_both_city_words_when_parsed_then_both_cities_are_in_the_filter_and_removed_from_the_text() {
        AddressQuery query = AddressQuery.parse("Torstraße 1 Berlin Hamburg");

        assertThat(query.text()).isEqualTo("torstr 1");
        assertThat(query.cities()).containsExactlyInAnyOrder(City.BERLIN, City.HAMBURG);
    }

    @Test
    void given_a_word_that_only_starts_with_a_city_name_when_parsed_then_it_stays_and_there_is_no_city_filter() {
        AddressQuery query = AddressQuery.parse("Hamburger Str 1");

        assertThat(query.text()).isEqualTo("hamburger str 1");
        assertThat(query.cities()).isEmpty();
    }

    @Test
    void given_no_city_word_when_parsed_then_the_city_filter_is_empty() {
        AddressQuery query = AddressQuery.parse("Torstraße 1, 10119");

        assertThat(query.text()).isEqualTo("torstr 1 10119");
        assertThat(query.cities()).isEmpty();
    }

    @Test
    void given_another_city_name_when_parsed_then_it_stays_in_the_text_and_there_is_no_city_filter() {
        AddressQuery query = AddressQuery.parse("Marienplatz 1 München");

        assertThat(query.text()).isEqualTo("marienplatz 1 muenchen");
        assertThat(query.cities()).isEmpty();
    }

    /** The city words come from the {@link City} constants, so a new city needs no parser change. */
    @Test
    void given_the_display_name_of_each_city_when_parsed_then_that_city_is_recognised() {
        for (City city : City.values()) {
            AddressQuery query = AddressQuery.parse("Teststraße 7 " + city.displayName());

            assertThat(query.text()).as("text for %s", city).isEqualTo("teststr 7");
            assertThat(query.cities()).as("cities for %s", city).containsExactly(city);
        }
    }

    @Test
    void given_a_city_word_when_parsed_then_the_postcode_and_the_house_number_are_still_recognised() {
        AddressQuery query = AddressQuery.parse("Hauptstr. 5, 10827 Berlin");

        assertThat(query.postcodes()).containsExactly("10827");
        assertThat(query.hasHouseNumber()).isTrue();
        assertThat(query.cities()).containsExactly(City.BERLIN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Berlin", "Hamburg", "Berlin Hamburg", " BERLIN, ", "Berlin ab"})
    void given_only_city_words_or_too_little_text_besides_them_when_parsed_then_it_is_rejected(String input) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> AddressQuery.parse(input))
                .satisfies(exception -> assertThat(exception.getMessage())
                        .isNotBlank()
                        .doesNotContainIgnoringCase("berlin")
                        .doesNotContainIgnoringCase("hamburg"));
    }

    @Test
    void given_100_characters_besides_a_city_word_when_parsed_then_the_length_rule_applies_after_the_removal() {
        String hundred = "a".repeat(100);

        AddressQuery query = AddressQuery.parse(hundred + " Berlin");

        assertThat(query.text()).isEqualTo(hundred);
        assertThat(query.cities()).containsExactly(City.BERLIN);
    }

    // --- postcodes (decision 5, Q-023) ---

    @Test
    void given_no_five_digit_token_when_parsed_then_there_is_no_postcode() {
        assertThat(AddressQuery.parse("Torstraße 1").postcodes()).isEmpty();
    }

    @Test
    void given_one_five_digit_token_when_parsed_then_it_is_the_postcode() {
        assertThat(AddressQuery.parse("Hauptstr. 5, 10827 Berlin").postcodes()).containsExactly("10827");
    }

    @Test
    void given_two_five_digit_tokens_when_parsed_then_both_are_postcodes() {
        assertThat(AddressQuery.parse("10117 Unter den Linden 1 80331").postcodes())
                .containsExactlyInAnyOrder("10117", "80331");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hauptstr 1011", "Hauptstr 101170", "Hauptstr 1 1011a"})
    void given_a_number_with_four_or_six_digits_when_parsed_then_it_is_no_postcode(String input) {
        assertThat(AddressQuery.parse(input).postcodes()).isEmpty();
    }

    // --- house number ---

    @ParameterizedTest
    @ValueSource(strings = {"Torstraße 12", "Torstraße 12a", "Torstraße 12 A", "10119 Torstraße 1", "1 Torstraße"})
    void given_a_house_number_token_when_parsed_then_the_query_has_a_house_number(String input) {
        assertThat(AddressQuery.parse(input).hasHouseNumber()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Torstraße", "Unter den Linden", "Torstraße 10119", "10119 Berlin"})
    void given_no_house_number_token_when_parsed_then_the_query_has_no_house_number(String input) {
        assertThat(AddressQuery.parse(input).hasHouseNumber()).isFalse();
    }

    // --- length limits (decision 6) ---

    @Test
    void given_three_characters_after_normalisation_when_parsed_then_the_query_is_valid() {
        assertThat(AddressQuery.parse("a 1").text()).isEqualTo("a 1");
    }

    @Test
    void given_100_characters_after_normalisation_when_parsed_then_the_query_is_valid() {
        String hundred = "a".repeat(100);

        assertThat(AddressQuery.parse(hundred).text()).hasSize(100);
    }

    @Test
    void given_a_long_input_that_has_at_most_100_characters_after_normalisation_when_parsed_then_it_is_valid() {
        String input = "Unter     den     Linden     1,,,,,,,,,,,,     10117     Mitte" + " ".repeat(100);

        assertThat(AddressQuery.parse(input).text()).isEqualTo("unter den linden 1 10117 mitte");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "  ab  ", "ä", "1"})
    void given_fewer_than_three_characters_after_normalisation_when_parsed_then_it_is_rejected(String input) {
        assertThatIllegalArgumentException().isThrownBy(() -> AddressQuery.parse(input));
    }

    @Test
    void given_101_characters_after_normalisation_when_parsed_then_it_is_rejected() {
        String tooLong = "quendelstieg " + "a".repeat(88);

        assertThatIllegalArgumentException().isThrownBy(() -> AddressQuery.parse(tooLong));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t\n", "...", ",;-/"})
    void given_blank_input_or_only_punctuation_when_parsed_then_it_is_rejected(String input) {
        assertThatIllegalArgumentException().isThrownBy(() -> AddressQuery.parse(input));
    }

    @Test
    void given_null_when_parsed_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> AddressQuery.parse(null));
    }

    @Test
    void given_a_too_long_input_when_rejected_then_the_message_does_not_contain_the_input() {
        String tooLong = "Quendelstieg 173k " + "x".repeat(100);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> AddressQuery.parse(tooLong))
                .satisfies(exception -> assertThat(exception.getMessage())
                        .isNotBlank()
                        .doesNotContainIgnoringCase("quendel")
                        .doesNotContain("173", "xxx"));
    }

    @Test
    void given_a_too_short_input_when_rejected_then_the_message_does_not_contain_the_input() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> AddressQuery.parse("Qz"))
                .satisfies(exception ->
                        assertThat(exception.getMessage()).isNotBlank().doesNotContainIgnoringCase("qz"));
    }

    // --- toString redacted (NFR-001, NFR-002) ---

    @Test
    void given_a_query_when_converted_to_a_string_then_the_text_and_postcodes_are_redacted() {
        AddressQuery query = AddressQuery.parse("Quendelstieg 173k, 12355 Berlin");

        assertThat(query.toString()).doesNotContainIgnoringCase("quendel").doesNotContain("173", "12355");
    }
}
