package de.myheatplan.usecases.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.domain.search.AddressMatch;
import de.myheatplan.domain.search.AddressQuery;
import de.myheatplan.domain.search.AddressSearchResult;
import de.myheatplan.domain.search.AddressSearchResultKind;
import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Use case of the address search (#71 criteria 1–4, decisions 3 and 5, Q-023): a postcode that is not in the active
 * address index answers {@code OUTSIDE_COVERAGE} before any similarity search; otherwise the candidates of the port
 * are ranked. The port gets the query text without city words and the cities of the query as a filter (decision 4 as
 * changed on 2026-12-22; an empty set means all cities). It is asked for the candidate pool size, not for the result
 * limit (#84). Both ports are fakes; no database.
 */
class SearchAddressTest {

    private static final SearchAddressSettings SETTINGS = new SearchAddressSettings(0.4, 10, 50);
    private static final Address RATHAUSMARKT_1 = new Address(
            City.HAMBURG,
            "02;1;01;102;0102;R0530;1",
            "Rathausmarkt",
            1,
            Optional.empty(),
            "20095",
            "Hamburg-Altstadt",
            "Hamburg-Mitte");
    private static final AddressMatch RATHAUSMARKT_1_MATCH =
            new AddressMatch(RATHAUSMARKT_1, new Wgs84Point(9.99302, 53.55073), 1.0);

    private final List<CandidateRequest> candidateRequests = new ArrayList<>();
    private final List<Set<String>> postcodeRequests = new ArrayList<>();
    private List<AddressMatch> candidatesToReturn = List.of();
    private Set<String> uncoveredPostcodes = Set.of();

    private final AddressCandidates candidates = (text, cities, threshold, limit) -> {
        candidateRequests.add(new CandidateRequest(text, Set.copyOf(cities), threshold, limit));
        return candidatesToReturn.stream().limit(limit).toList();
    };
    private final CoveredPostcodes coveredPostcodes = postcodes -> {
        postcodeRequests.add(Set.copyOf(postcodes));
        Set<String> uncovered = new HashSet<>(postcodes);
        uncovered.retainAll(uncoveredPostcodes);
        return uncovered;
    };
    private final SearchAddress searchAddress = new SearchAddress(candidates, coveredPostcodes, SETTINGS);

    // --- criterion 3: outside coverage ---

    @Test
    void given_an_uncovered_postcode_when_searching_then_it_is_outside_coverage_without_a_similarity_search() {
        uncoveredPostcodes = Set.of("80331");

        AddressSearchResult result = searchAddress.search(AddressQuery.parse("Marienplatz 1, 80331 München"));

        assertThat(result).isEqualTo(AddressSearchResult.outsideCoverage());
        assertThat(postcodeRequests).containsExactly(Set.of("80331"));
        assertThat(candidateRequests).isEmpty();
    }

    @Test
    void given_one_uncovered_and_one_covered_postcode_when_searching_then_it_is_outside_coverage() {
        uncoveredPostcodes = Set.of("80331");

        AddressSearchResult result = searchAddress.search(AddressQuery.parse("Rathausmarkt 1 20095 80331"));

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.OUTSIDE_COVERAGE);
        assertThat(postcodeRequests).containsExactly(Set.of("20095", "80331"));
        assertThat(candidateRequests).isEmpty();
    }

    // --- criteria 1, 2 and 4: similarity search ---

    @Test
    void
            given_a_covered_postcode_and_a_city_word_when_searching_then_the_port_is_asked_with_text_city_threshold_pool() {
        candidatesToReturn = List.of(RATHAUSMARKT_1_MATCH);

        AddressSearchResult result = searchAddress.search(AddressQuery.parse("Rathausmarkt 1, 20095 Hamburg"));

        assertThat(postcodeRequests).containsExactly(Set.of("20095"));
        assertThat(candidateRequests)
                .containsExactly(new CandidateRequest("rathausmarkt 1 20095", Set.of(City.HAMBURG), 0.4, 50));
        assertThat(result).isEqualTo(AddressSearchResult.match(RATHAUSMARKT_1_MATCH));
    }

    @Test
    void given_both_city_words_when_searching_then_the_port_is_asked_with_both_cities() {
        searchAddress.search(AddressQuery.parse("Torstraße 1 Berlin Hamburg"));

        assertThat(candidateRequests)
                .containsExactly(new CandidateRequest("torstr 1", Set.of(City.BERLIN, City.HAMBURG), 0.4, 50));
    }

    @Test
    void given_no_postcode_and_no_city_word_when_searching_then_all_cities_are_searched_and_ranked() {
        candidatesToReturn = List.of(RATHAUSMARKT_1_MATCH);

        AddressSearchResult result = searchAddress.search(AddressQuery.parse("Rathausmarkt"));

        assertThat(candidateRequests).containsExactly(new CandidateRequest("rathausmarkt", Set.of(), 0.4, 50));
        assertThat(result).isEqualTo(AddressSearchResult.candidates(List.of(RATHAUSMARKT_1_MATCH)));
    }

    @Test
    void given_no_candidates_when_searching_then_it_is_not_found() {
        AddressSearchResult result = searchAddress.search(AddressQuery.parse("Quatschweg 99, 20095"));

        assertThat(result).isEqualTo(AddressSearchResult.notFound());
        assertThat(candidateRequests).hasSize(1);
    }

    @Test
    void given_more_candidates_than_the_limit_when_searching_then_the_ranking_applies_the_configured_limit() {
        candidatesToReturn = rathausmarkt(1, 12);

        AddressSearchResult result = searchAddress.search(AddressQuery.parse("Rathausmarkt"));

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.CANDIDATES);
        assertThat(result.addresses()).hasSize(10);
    }

    // --- candidate pool (#84) ---

    /** #84 criterion 1: the fake port cuts its candidates to the requested number, as the database does. */
    @Test
    void given_the_exact_address_after_the_limit_in_the_pool_when_searching_then_it_is_a_match() {
        List<AddressMatch> pool = new ArrayList<>(rathausmarkt(2, 16));
        pool.add(RATHAUSMARKT_1_MATCH);
        candidatesToReturn = pool;

        AddressSearchResult result = searchAddress.search(AddressQuery.parse("Rathausmarkt 1"));

        assertThat(result).isEqualTo(AddressSearchResult.match(RATHAUSMARKT_1_MATCH));
    }

    /** #84 criterion 3. */
    @Test
    void given_a_full_pool_of_50_candidates_when_searching_then_only_the_limit_is_returned() {
        candidatesToReturn = rathausmarkt(1, 50);

        AddressSearchResult result = searchAddress.search(AddressQuery.parse("Rathausmarkt"));

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.CANDIDATES);
        assertThat(result.addresses()).hasSize(10);
    }

    // --- errors of the ports propagate ---

    @Test
    void given_the_candidates_port_fails_when_searching_then_the_exception_propagates() {
        IllegalStateException failure = new IllegalStateException("database unavailable");
        SearchAddress failing = new SearchAddress(
                (text, cities, threshold, limit) -> {
                    throw failure;
                },
                coveredPostcodes,
                SETTINGS);

        assertThatThrownBy(() -> failing.search(AddressQuery.parse("Rathausmarkt 1")))
                .isSameAs(failure);
    }

    @Test
    void given_the_postcode_port_fails_when_searching_then_the_exception_propagates() {
        IllegalStateException failure = new IllegalStateException("database unavailable");
        SearchAddress failing = new SearchAddress(
                candidates,
                postcodes -> {
                    throw failure;
                },
                SETTINGS);

        assertThatThrownBy(() -> failing.search(AddressQuery.parse("Rathausmarkt 1, 20095")))
                .isSameAs(failure);
        assertThat(candidateRequests).isEmpty();
    }

    private static List<AddressMatch> rathausmarkt(int firstNumber, int lastNumber) {
        return IntStream.rangeClosed(firstNumber, lastNumber)
                .mapToObj(number -> new AddressMatch(
                        new Address(
                                City.HAMBURG,
                                "key-" + number,
                                "Rathausmarkt",
                                number,
                                Optional.empty(),
                                "20095",
                                "Hamburg-Altstadt",
                                "Hamburg-Mitte"),
                        new Wgs84Point(9.99, 53.55),
                        0.9))
                .toList();
    }

    /** One call of the candidates port. */
    private record CandidateRequest(String text, Set<City> cities, double threshold, int limit) {}
}
