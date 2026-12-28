package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import de.myheatplan.domain.search.AddressMatch;
import de.myheatplan.domain.search.AddressSearchResultKind;
import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.search.AddressCandidates;
import de.myheatplan.usecases.search.CoveredPostcodes;
import de.myheatplan.usecases.search.SearchAddress;
import de.myheatplan.usecases.search.SearchAddressSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Controller of {@code POST /api/v1/addresses/search} (#71): request → use case → response, with the real use case
 * and fake ports; no Spring context. An invalid query is rejected before any port is called, and the exception
 * message does not contain the typed text (NFR-001, NFR-002).
 */
class AddressSearchControllerTest {

    private static final Address RATHAUSMARKT_1 = new Address(
            City.HAMBURG,
            "02;1;01;102;0102;R0530;1",
            "Rathausmarkt",
            1,
            Optional.empty(),
            "20095",
            "Hamburg-Altstadt",
            "Hamburg-Mitte");

    private final List<String> searchedTexts = new ArrayList<>();
    private final List<Set<String>> checkedPostcodes = new ArrayList<>();
    private final AddressCandidates candidates = (text, cities, threshold, limit) -> {
        searchedTexts.add(text);
        return List.of(new AddressMatch(RATHAUSMARKT_1, new Wgs84Point(9.99302, 53.55073), 1.0));
    };
    private final CoveredPostcodes coveredPostcodes = postcodes -> {
        checkedPostcodes.add(postcodes);
        return Set.of();
    };
    private final AddressSearchController controller = new AddressSearchController(
            new SearchAddress(candidates, coveredPostcodes, new SearchAddressSettings(0.5, 10, 50)));

    @Test
    void given_a_valid_query_when_searching_then_the_use_case_result_is_returned_as_response() {
        AddressSearchResponse response = controller.search(new AddressSearchRequest("Rathausmarkt 1"));

        assertThat(response.result()).isEqualTo(AddressSearchResultKind.MATCH);
        assertThat(response.addresses()).singleElement().satisfies(found -> {
            assertThat(found.formatted()).isEqualTo("Rathausmarkt 1, 20095 Hamburg");
            assertThat(found.city()).isEqualTo(City.HAMBURG);
            assertThat(found.location().coordinates()).containsExactly(9.99302, 53.55073);
        });
        assertThat(searchedTexts).containsExactly("rathausmarkt 1");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "Qz",
                "",
                "   ",
                "...",
                "Quendelstieg 173k xxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx"
            })
    void given_an_invalid_query_when_searching_then_it_is_rejected_before_the_use_case_without_the_text(String query) {
        AddressSearchRequest request = new AddressSearchRequest(query);

        assertThatExceptionOfType(InvalidSearchQueryException.class)
                .isThrownBy(() -> controller.search(request))
                .satisfies(exception -> assertThat(exception.getMessage())
                        .isNotBlank()
                        .doesNotContainIgnoringCase("quendel")
                        .doesNotContainIgnoringCase("qz")
                        .doesNotContain("173"));
        assertThat(searchedTexts).isEmpty();
        assertThat(checkedPostcodes).isEmpty();
    }

    @Test
    void given_a_request_without_query_when_searching_then_it_is_rejected_before_the_use_case() {
        AddressSearchRequest request = new AddressSearchRequest(null);

        assertThatExceptionOfType(InvalidSearchQueryException.class).isThrownBy(() -> controller.search(request));
        assertThat(searchedTexts).isEmpty();
        assertThat(checkedPostcodes).isEmpty();
    }
}
