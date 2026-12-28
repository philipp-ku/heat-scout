package de.myheatplan.domain.search;

import static de.myheatplan.domain.search.SearchTestAddresses.berlin;
import static de.myheatplan.domain.search.SearchTestAddresses.hamburg;
import static de.myheatplan.domain.search.SearchTestAddresses.match;
import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Ranking and result kind of an address search (#71 criteria 1, 2 and 4; decision 3 as amended):
 *
 * <ul>
 *   <li>{@code MATCH} if the query has a house number and exactly one candidate contains every query word as a word
 *       of its search text ({@code AddressSearchText.of}, split on spaces), with the address's number plus suffix as
 *       one of the query words and every word of its street among the query words; word order does not matter;
 *       city words are not query words (decision 4 as changed on 2026-12-22: the city is a filter of the
 *       candidates, never part of the search text);
 *   <li>otherwise {@code CANDIDATES}, ordered by "contains all query words" first (#84, decision 2), then similarity
 *       (descending), then "starts with the query" first, then street, numeric house number, suffix
 *       (none first), postcode, limited;
 *   <li>no candidates: {@code NOT_FOUND}.
 * </ul>
 */
class AddressRankingTest {

    private static final int LIMIT = 10;

    private static final Address UNTER_DEN_LINDEN_1 = berlin("Unter den Linden", 1, "10117");
    private static final Address TORSTRASSE_1_BERLIN = berlin("Torstraße", 1, "10119");
    private static final Address TORSTRASSE_1A_BERLIN = berlin("Torstraße", 1, Optional.of("A"), "10119");
    private static final Address TORSTRASSE_1_HAMBURG = hamburg("Torstraße", 1, "22041", "Wandsbek");
    private static final Address RATHAUSMARKT_1 = hamburg("Rathausmarkt", 1, "20095", "Hamburg-Altstadt");
    private static final Address RATHAUSMARKT_5 = hamburg("Rathausmarkt", 5, "20095", "Hamburg-Altstadt");
    private static final Address HAUPTSTRASSE_120 = berlin("Hauptstraße", 120, "10827");
    private static final Address STRASSE_DES_17_JUNI_135 = berlin("Straße des 17. Juni", 135, "10623");

    // --- NOT_FOUND (criterion 4) ---

    @Test
    void given_no_candidates_when_selecting_then_the_result_is_not_found() {
        AddressSearchResult result = AddressRanking.select(AddressQuery.parse("Quatschweg 99"), List.of(), LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.notFound());
    }

    // --- MATCH (criterion 1, decision 3 as amended) ---

    @Test
    void given_one_candidate_with_all_query_words_and_the_house_number_when_selecting_then_it_is_a_match() {
        AddressMatch rathausmarkt1 = match(RATHAUSMARKT_1, 1.0);

        AddressSearchResult result = AddressRanking.select(
                AddressQuery.parse("Rathausmarkt 1"), List.of(match(RATHAUSMARKT_5, 0.87), rathausmarkt1), LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.match(rathausmarkt1));
    }

    /** Found in the calibration run: the query words are all in a longer street name of another street. */
    @Test
    void given_a_candidate_whose_street_has_words_missing_in_the_query_when_selecting_then_it_is_no_match() {
        AddressMatch neueGrosseBergstrasse1 =
                match(hamburg("Neue Große Bergstraße", 1, "22767", "Altona-Altstadt"), 1.0);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Große Bergstraße 1"), List.of(neueGrosseBergstrasse1), LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.candidates(List.of(neueGrosseBergstrasse1)));
    }

    @Test
    void given_the_same_address_in_both_cities_when_selecting_without_city_then_both_are_candidates_first() {
        AddressMatch berlin = match(TORSTRASSE_1_BERLIN, 1.0);
        AddressMatch hamburg = match(TORSTRASSE_1_HAMBURG, 1.0);
        AddressMatch other = match(TORSTRASSE_1A_BERLIN, 0.78);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Torstraße 1"), List.of(other, hamburg, berlin), LIMIT);

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.CANDIDATES);
        assertThat(result.addresses()).containsExactly(berlin, hamburg, other);
    }

    /**
     * The city filter passes only the Hamburg candidate; the city word is not part of the query words, because the
     * search text of an address has no city name.
     */
    @Test
    void given_a_city_word_and_only_the_candidate_of_that_city_when_selecting_then_that_address_is_a_match() {
        AddressMatch hamburg = match(TORSTRASSE_1_HAMBURG, 1.0);

        for (String input : List.of("Torstraße 1 Hamburg", "Torstr. 1 Hamburg", "Hamburg, Torstraße 1")) {
            AddressSearchResult result = AddressRanking.select(AddressQuery.parse(input), List.of(hamburg), LIMIT);

            assertThat(result).as(input).isEqualTo(AddressSearchResult.match(hamburg));
        }
    }

    @Test
    void given_the_same_address_in_both_cities_when_the_query_has_a_postcode_then_that_address_is_a_match() {
        AddressMatch berlin = match(TORSTRASSE_1_BERLIN, 0.6);
        AddressMatch hamburg = match(TORSTRASSE_1_HAMBURG, 1.0);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Torstraße 1, 22041"), List.of(berlin, hamburg), LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.match(hamburg));
    }

    @Test
    void given_the_query_words_in_any_order_when_selecting_then_the_address_is_a_match() {
        AddressMatch unterDenLinden1 = match(UNTER_DEN_LINDEN_1, 0.74);
        AddressMatch unterDenLinden2 = match(berlin("Unter den Linden", 2, "10117"), 0.7);

        for (String input : List.of(
                "Unter den Linden 1 Berlin",
                "Berlin, Unter den Linden 1",
                "Unter den Linden 1, 10117",
                "10117 Berlin Mitte Unter den Linden 1")) {
            AddressSearchResult result =
                    AddressRanking.select(AddressQuery.parse(input), List.of(unterDenLinden2, unterDenLinden1), LIMIT);

            assertThat(result).as(input).isEqualTo(AddressSearchResult.match(unterDenLinden1));
        }
    }

    @Test
    void given_a_unique_candidate_with_all_words_but_lower_similarity_when_selecting_then_it_is_still_a_match() {
        AddressMatch berlin = match(TORSTRASSE_1_BERLIN, 0.6);
        AddressMatch hamburg = match(TORSTRASSE_1_HAMBURG, 0.55);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Torstraße 1 22041"), List.of(berlin, hamburg), LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.match(hamburg));
    }

    @Test
    void given_a_query_without_house_number_when_one_candidate_contains_all_words_then_it_is_never_a_match() {
        AddressMatch rathausmarkt1 = match(RATHAUSMARKT_1, 1.0);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Rathausmarkt"), List.of(rathausmarkt1), LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.candidates(List.of(rathausmarkt1)));
    }

    @Test
    void given_a_word_that_matches_only_by_similarity_when_selecting_then_it_is_no_match() {
        AddressMatch rathausmarkt1 = match(RATHAUSMARKT_1, 0.71);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Rathausmrkt 1"), List.of(rathausmarkt1), LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.candidates(List.of(rathausmarkt1)));
    }

    @Test
    void given_house_number_1_when_the_only_candidate_is_1a_then_it_is_no_match() {
        AddressMatch torstrasse1a = match(TORSTRASSE_1A_BERLIN, 0.78);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Torstraße 1 Berlin"), List.of(torstrasse1a), LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.candidates(List.of(torstrasse1a)));
    }

    @Test
    void given_house_number_12_when_the_only_candidate_is_120_then_it_is_no_match() {
        AddressMatch hauptstrasse120 = match(HAUPTSTRASSE_120, 0.79);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Hauptstraße 12"), List.of(hauptstrasse120), LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.candidates(List.of(hauptstrasse120)));
    }

    @Test
    void given_a_number_and_suffix_when_both_1_and_1a_are_candidates_then_1a_is_the_match() {
        AddressMatch torstrasse1 = match(TORSTRASSE_1_BERLIN, 0.78);
        AddressMatch torstrasse1a = match(TORSTRASSE_1A_BERLIN, 1.0);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Torstraße 1 a"), List.of(torstrasse1, torstrasse1a), LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.match(torstrasse1a));
    }

    @Test
    void given_a_number_that_is_only_part_of_the_street_name_when_selecting_then_it_is_no_house_number_match() {
        AddressMatch strasseDes17Juni135 = match(STRASSE_DES_17_JUNI_135, 1.0);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Straße des 17. Juni"), List.of(strasseDes17Juni135), LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.candidates(List.of(strasseDes17Juni135)));
    }

    // --- CANDIDATES ordering (criterion 2) ---

    @Test
    void given_different_similarities_when_selecting_then_the_most_similar_comes_first() {
        AddressMatch low = match(berlin("Alpha", 1, "10115"), 0.6);
        AddressMatch high = match(berlin("Zeta", 9, "10115"), 0.9);
        AddressMatch middle = match(berlin("Beta", 5, "10115"), 0.7);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Gamma"), List.of(low, high, middle), LIMIT);

        assertThat(result.addresses()).containsExactly(high, middle, low);
    }

    @Test
    void given_equal_similarity_when_one_contains_all_query_words_then_it_comes_first() {
        AddressMatch lindenstrasse = match(berlin("Lindenstraße", 3, "10969"), 0.8);
        AddressMatch unterDenLinden = match(UNTER_DEN_LINDEN_1, 0.8);

        AddressSearchResult result = AddressRanking.select(
                AddressQuery.parse("Linden Mitte"), List.of(lindenstrasse, unterDenLinden), LIMIT);

        assertThat(result.addresses()).containsExactly(unterDenLinden, lindenstrasse);
    }

    @Test
    void given_equal_similarity_when_selecting_then_street_orders_before_house_number() {
        AddressMatch beta1 = match(berlin("Beta", 1, "10115"), 0.8);
        AddressMatch alpha9 = match(berlin("Alpha", 9, "10115"), 0.8);

        AddressSearchResult result = AddressRanking.select(AddressQuery.parse("Gamma"), List.of(beta1, alpha9), LIMIT);

        assertThat(result.addresses()).containsExactly(alpha9, beta1);
    }

    @Test
    void given_equal_similarity_and_street_when_selecting_then_house_numbers_are_ordered_numerically() {
        AddressMatch number10 = match(berlin("Alpha", 10, "10115"), 0.8);
        AddressMatch number2 = match(berlin("Alpha", 2, "10115"), 0.8);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Alpha"), List.of(number10, number2), LIMIT);

        assertThat(result.addresses()).containsExactly(number2, number10);
    }

    @Test
    void given_equal_similarity_street_and_number_when_selecting_then_no_suffix_comes_before_suffix_A_and_B() {
        AddressMatch suffixB = match(berlin("Alpha", 2, Optional.of("B"), "10115"), 0.8);
        AddressMatch suffixA = match(berlin("Alpha", 2, Optional.of("A"), "10115"), 0.8);
        AddressMatch noSuffix = match(berlin("Alpha", 2, "10115"), 0.8);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Alpha"), List.of(suffixB, suffixA, noSuffix), LIMIT);

        assertThat(result.addresses()).containsExactly(noSuffix, suffixA, suffixB);
    }

    @Test
    void given_equal_similarity_street_number_and_suffix_when_selecting_then_the_postcode_decides() {
        AddressMatch hamburg = match(TORSTRASSE_1_HAMBURG, 1.0);
        AddressMatch berlin = match(TORSTRASSE_1_BERLIN, 1.0);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Torstraße 1"), List.of(hamburg, berlin), LIMIT);

        assertThat(result.addresses()).containsExactly(berlin, hamburg);
    }

    @Test
    void given_candidates_in_any_input_order_when_selecting_then_the_result_is_the_same() {
        List<AddressMatch> candidates = new ArrayList<>(List.of(
                match(berlin("Alpha", 10, "10115"), 0.8),
                match(berlin("Alpha", 2, "10115"), 0.8),
                match(berlin("Alpha", 2, Optional.of("A"), "10115"), 0.8),
                match(berlin("Beta", 1, "10115"), 0.8),
                match(berlin("Beta", 1, "10117"), 0.8),
                match(berlin("Gamma", 1, "10115"), 0.95),
                match(berlin("Delta", 4, "10115"), 0.55)));
        AddressSearchResult expected = AddressRanking.select(AddressQuery.parse("Alpha"), candidates, LIMIT);
        Random random = new Random(71);

        for (int attempt = 0; attempt < 20; attempt++) {
            Collections.shuffle(candidates, random);

            assertThat(AddressRanking.select(AddressQuery.parse("Alpha"), candidates, LIMIT))
                    .isEqualTo(expected);
        }
        assertThat(expected.addresses())
                .extracting(m -> m.address().street() + " " + m.address().houseNumber()
                        + m.address().houseNumberSuffix().orElse("") + " "
                        + m.address().postcode())
                .containsExactly(
                        "Alpha 2 10115",
                        "Alpha 2A 10115",
                        "Alpha 10 10115",
                        "Gamma 1 10115",
                        "Beta 1 10115",
                        "Beta 1 10117",
                        "Delta 4 10115");
    }

    // --- complete candidates before more similar ones (#84) ---

    /** #84 criterion 1. */
    @Test
    void given_one_exact_address_behind_more_similar_ones_than_the_limit_when_selecting_then_it_is_a_match() {
        List<AddressMatch> candidates = new ArrayList<>(buchholzerStrasse(LIMIT + 1));
        AddressMatch exact = match(numberedStreet(55, 4), 0.5);
        candidates.add(exact);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Straße 55 4 Buchholz"), candidates, LIMIT);

        assertThat(result).isEqualTo(AddressSearchResult.match(exact));
    }

    /** #84 criterion 2: "Straße 55 4" and "Straße 4 55" both have every word and a queried house number. */
    @Test
    void given_two_exact_addresses_behind_more_similar_ones_than_the_limit_when_selecting_then_both_are_listed() {
        List<AddressMatch> candidates = new ArrayList<>(buchholzerStrasse(LIMIT + 1));
        AddressMatch street55 = match(numberedStreet(55, 4), 0.52);
        AddressMatch street4 = match(numberedStreet(4, 55), 0.5);
        candidates.add(street4);
        candidates.add(street55);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Straße 55 4 Buchholz"), candidates, LIMIT);

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.CANDIDATES);
        assertThat(result.addresses()).startsWith(street55, street4);
    }

    /** #84 criterion 3. */
    @Test
    void given_a_pool_of_50_with_two_exact_addresses_when_selecting_then_the_list_is_not_longer_than_the_limit() {
        List<AddressMatch> candidates = new ArrayList<>(buchholzerStrasse(48));
        candidates.add(match(numberedStreet(55, 4), 0.5));
        candidates.add(match(numberedStreet(4, 55), 0.5));

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Straße 55 4 Buchholz"), candidates, LIMIT);

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.CANDIDATES);
        assertThat(result.addresses()).hasSize(LIMIT);
    }

    /** "Berliner Straße 41" also has every word of "Straße 41 41" and the same similarity. */
    @Test
    void given_two_exact_addresses_and_more_equal_ones_than_the_limit_when_selecting_then_the_exact_ones_come_first() {
        AddressMatch blankenburg = match(berlin("Straße 41", 41, "13129"), 1.0);
        AddressMatch pankow = match(berlin("Straße 41", 41, "13158"), 1.0);
        List<AddressMatch> candidates = new ArrayList<>(IntStream.rangeClosed(1, LIMIT + 1)
                .mapToObj(number -> match(berlin("Berliner Straße", 41, "" + (10100 + number)), 1.0))
                .toList());
        candidates.add(pankow);
        candidates.add(blankenburg);

        AddressSearchResult result = AddressRanking.select(AddressQuery.parse("Straße 41 41"), candidates, LIMIT);

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.CANDIDATES);
        assertThat(result.addresses()).hasSize(LIMIT).startsWith(blankenburg, pankow);
    }

    @Test
    void given_a_complete_address_with_low_similarity_when_selecting_then_it_comes_before_incomplete_ones() {
        AddressMatch incomplete = match(berlin("Lindenstraße", 3, "10969"), 0.9);
        AddressMatch complete = match(UNTER_DEN_LINDEN_1, 0.5);

        AddressSearchResult result =
                AddressRanking.select(AddressQuery.parse("Linden Mitte"), List.of(incomplete, complete), LIMIT);

        assertThat(result.addresses()).containsExactly(complete, incomplete);
    }

    @Test
    void given_several_complete_addresses_when_selecting_then_they_are_ordered_by_similarity_among_themselves() {
        AddressMatch incomplete = match(berlin("Lindenstraße", 3, "10969"), 0.9);
        AddressMatch lessSimilar = match(UNTER_DEN_LINDEN_1, 0.5);
        AddressMatch moreSimilar = match(berlin("Unter den Linden", 2, "10117"), 0.7);

        AddressSearchResult result = AddressRanking.select(
                AddressQuery.parse("Linden Mitte"), List.of(incomplete, lessSimilar, moreSimilar), LIMIT);

        assertThat(result.addresses()).containsExactly(moreSimilar, lessSimilar, incomplete);
    }

    // --- limit ---

    @Test
    void given_more_candidates_than_the_limit_when_selecting_then_only_the_best_up_to_the_limit_are_returned() {
        List<AddressMatch> candidates = IntStream.rangeClosed(1, 12)
                .mapToObj(number -> match(berlin("Alpha", number, "10115"), 0.5 + number / 100.0))
                .toList();

        AddressSearchResult result = AddressRanking.select(AddressQuery.parse("Alpha"), candidates, LIMIT);

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.CANDIDATES);
        assertThat(result.addresses())
                .hasSize(LIMIT)
                .extracting(m -> m.address().houseNumber())
                .containsExactly(12, 11, 10, 9, 8, 7, 6, 5, 4, 3);
    }

    // --- helpers ---

    /** Addresses that resemble "Straße 55 4 Buchholz" more than the exact address, but lack the word "buchholz". */
    private static List<AddressMatch> buchholzerStrasse(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(number -> match(berlin("Buchholzer Straße", number, "13156"), 0.71))
                .toList();
    }

    private static Address numberedStreet(int streetNumber, int houseNumber) {
        return new Address(
                City.BERLIN,
                "numbered-" + streetNumber + "-" + houseNumber,
                "Straße " + streetNumber,
                houseNumber,
                Optional.empty(),
                "13127",
                "Französisch Buchholz",
                "Pankow");
    }
}
