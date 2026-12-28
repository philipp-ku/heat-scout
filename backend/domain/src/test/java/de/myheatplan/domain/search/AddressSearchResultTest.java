package de.myheatplan.domain.search;

import static de.myheatplan.domain.search.SearchTestAddresses.berlin;
import static de.myheatplan.domain.search.SearchTestAddresses.match;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Result of an address search (#71, decision 2): {@code MATCH} carries exactly one address (criterion 1),
 * {@code CANDIDATES} a non-empty ranked list (criterion 2), {@code NOT_FOUND} and {@code OUTSIDE_COVERAGE} none
 * (criteria 3 and 4).
 */
class AddressSearchResultTest {

    private static final AddressMatch TORSTRASSE_1 = match(berlin("Torstraße", 1, "10119"), 1.0);
    private static final AddressMatch TORSTRASSE_2 = match(berlin("Torstraße", 2, "10119"), 0.9);

    // --- factories ---

    @Test
    void given_one_address_when_creating_a_match_then_the_kind_is_MATCH_with_that_address() {
        AddressSearchResult result = AddressSearchResult.match(TORSTRASSE_1);

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.MATCH);
        assertThat(result.addresses()).containsExactly(TORSTRASSE_1);
    }

    @Test
    void given_ranked_addresses_when_creating_candidates_then_the_kind_is_CANDIDATES_in_the_given_order() {
        AddressSearchResult result = AddressSearchResult.candidates(List.of(TORSTRASSE_2, TORSTRASSE_1));

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.CANDIDATES);
        assertThat(result.addresses()).containsExactly(TORSTRASSE_2, TORSTRASSE_1);
    }

    @Test
    void when_creating_not_found_then_the_kind_is_NOT_FOUND_without_addresses() {
        AddressSearchResult result = AddressSearchResult.notFound();

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.NOT_FOUND);
        assertThat(result.addresses()).isEmpty();
    }

    @Test
    void when_creating_outside_coverage_then_the_kind_is_OUTSIDE_COVERAGE_without_addresses() {
        AddressSearchResult result = AddressSearchResult.outsideCoverage();

        assertThat(result.kind()).isEqualTo(AddressSearchResultKind.OUTSIDE_COVERAGE);
        assertThat(result.addresses()).isEmpty();
    }

    @Test
    void result_kinds_are_exactly_the_four_agreed_kinds_in_order() {
        assertThat(AddressSearchResultKind.values())
                .containsExactly(
                        AddressSearchResultKind.MATCH,
                        AddressSearchResultKind.CANDIDATES,
                        AddressSearchResultKind.NOT_FOUND,
                        AddressSearchResultKind.OUTSIDE_COVERAGE);
    }

    // --- invariants ---

    @Test
    void given_MATCH_without_address_when_created_then_it_is_rejected() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AddressSearchResult(AddressSearchResultKind.MATCH, List.of()));
    }

    @Test
    void given_MATCH_with_two_addresses_when_created_then_it_is_rejected() {
        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        new AddressSearchResult(AddressSearchResultKind.MATCH, List.of(TORSTRASSE_1, TORSTRASSE_2)));
    }

    @Test
    void given_CANDIDATES_without_address_when_created_then_it_is_rejected() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AddressSearchResult(AddressSearchResultKind.CANDIDATES, List.of()));
    }

    @Test
    void given_CANDIDATES_with_one_address_when_created_then_it_is_accepted() {
        assertThat(new AddressSearchResult(AddressSearchResultKind.CANDIDATES, List.of(TORSTRASSE_1)).addresses())
                .containsExactly(TORSTRASSE_1);
    }

    @Test
    void given_NOT_FOUND_with_an_address_when_created_then_it_is_rejected() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new AddressSearchResult(AddressSearchResultKind.NOT_FOUND, List.of(TORSTRASSE_1)));
    }

    @Test
    void given_OUTSIDE_COVERAGE_with_an_address_when_created_then_it_is_rejected() {
        assertThatIllegalArgumentException()
                .isThrownBy(
                        () -> new AddressSearchResult(AddressSearchResultKind.OUTSIDE_COVERAGE, List.of(TORSTRASSE_1)));
    }

    @Test
    void given_no_kind_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new AddressSearchResult(null, List.of(TORSTRASSE_1)));
    }

    @Test
    void given_no_address_list_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new AddressSearchResult(AddressSearchResultKind.NOT_FOUND, null));
    }

    // --- defensive copy ---

    @Test
    void given_a_mutable_list_when_created_then_later_changes_of_the_list_do_not_change_the_result() {
        List<AddressMatch> addresses = new ArrayList<>(List.of(TORSTRASSE_1));
        AddressSearchResult result = AddressSearchResult.candidates(addresses);

        addresses.add(TORSTRASSE_2);

        assertThat(result.addresses()).containsExactly(TORSTRASSE_1);
    }

    @Test
    void given_a_result_when_changing_its_addresses_then_it_is_not_possible() {
        AddressSearchResult result = AddressSearchResult.candidates(List.of(TORSTRASSE_1));

        assertThatThrownBy(() -> result.addresses().add(TORSTRASSE_2))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
