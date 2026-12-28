package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import de.myheatplan.domain.search.AddressMatch;
import de.myheatplan.domain.search.AddressSearchResult;
import de.myheatplan.domain.search.AddressSearchResultKind;
import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Maps the domain result of an address search to the response DTOs (#71 criteria 1–4, decision 2): result kind,
 * formatted address {@code "<street> <number><suffix>, <postcode> <city>"}, the address parts, the city and the
 * location as a GeoJSON {@code Point} {@code [longitude, latitude]} that the lookup (#72) accepts unchanged; an absent
 * suffix is {@code null} (omitted in JSON).
 */
class AddressSearchResponseMapperTest {

    private static final Address WERDERSTRASSE_20A = new Address(
            City.BERLIN, "0000000002", "Werderstraße", 20, Optional.of("A"), "13587", "Hakenfelde", "Spandau");
    private static final Address RATHAUSMARKT_1 = new Address(
            City.HAMBURG,
            "02;1;01;102;0102;R0530;1",
            "Rathausmarkt",
            1,
            Optional.empty(),
            "20095",
            "Hamburg-Altstadt",
            "Hamburg-Mitte");
    private static final AddressMatch WERDERSTRASSE_20A_MATCH =
            new AddressMatch(WERDERSTRASSE_20A, new Wgs84Point(13.21712, 52.55317), 1.0);
    private static final AddressMatch RATHAUSMARKT_1_MATCH =
            new AddressMatch(RATHAUSMARKT_1, new Wgs84Point(9.99302, 53.55073), 0.8);

    private final AddressSearchResponseMapper mapper = new AddressSearchResponseMapper();

    @Test
    void given_a_match_of_a_Berlin_address_with_suffix_when_mapping_then_all_parts_and_the_formatted_text_are_set() {
        AddressSearchResponse response = mapper.toResponse(AddressSearchResult.match(WERDERSTRASSE_20A_MATCH));

        assertThat(response.result()).isEqualTo(AddressSearchResultKind.MATCH);
        assertThat(response.addresses())
                .containsExactly(new FoundAddressResponse(
                        "Werderstraße 20A, 13587 Berlin",
                        "Werderstraße",
                        20,
                        "A",
                        "13587",
                        "Hakenfelde",
                        City.BERLIN,
                        new GeoJsonGeometry("Point", List.of(13.21712, 52.55317))));
    }

    @Test
    void given_a_Hamburg_address_without_suffix_when_mapping_then_the_suffix_is_null_and_the_city_is_Hamburg() {
        AddressSearchResponse response = mapper.toResponse(AddressSearchResult.match(RATHAUSMARKT_1_MATCH));

        FoundAddressResponse found = response.addresses().getFirst();
        assertThat(found.formatted()).isEqualTo("Rathausmarkt 1, 20095 Hamburg");
        assertThat(found.street()).isEqualTo("Rathausmarkt");
        assertThat(found.houseNumber()).isEqualTo(1);
        assertThat(found.houseNumberSuffix()).isNull();
        assertThat(found.postcode()).isEqualTo("20095");
        assertThat(found.district()).isEqualTo("Hamburg-Altstadt");
        assertThat(found.city()).isEqualTo(City.HAMBURG);
    }

    @Test
    void given_a_match_when_mapping_then_the_location_is_a_GeoJSON_point_with_longitude_first() {
        GeoJsonGeometry location = mapper.toResponse(AddressSearchResult.match(RATHAUSMARKT_1_MATCH))
                .addresses()
                .getFirst()
                .location();

        assertThat(location.type()).isEqualTo("Point");
        assertThat(location.coordinates()).containsExactly(9.99302, 53.55073);
    }

    @Test
    void given_candidates_when_mapping_then_all_addresses_are_kept_in_their_order() {
        AddressSearchResponse response = mapper.toResponse(
                AddressSearchResult.candidates(List.of(RATHAUSMARKT_1_MATCH, WERDERSTRASSE_20A_MATCH)));

        assertThat(response.result()).isEqualTo(AddressSearchResultKind.CANDIDATES);
        assertThat(response.addresses())
                .extracting(FoundAddressResponse::formatted)
                .containsExactly("Rathausmarkt 1, 20095 Hamburg", "Werderstraße 20A, 13587 Berlin");
    }

    @Test
    void given_not_found_when_mapping_then_the_response_has_no_addresses() {
        AddressSearchResponse response = mapper.toResponse(AddressSearchResult.notFound());

        assertThat(response.result()).isEqualTo(AddressSearchResultKind.NOT_FOUND);
        assertThat(response.addresses()).isEmpty();
    }

    @Test
    void given_outside_coverage_when_mapping_then_the_response_has_no_addresses() {
        AddressSearchResponse response = mapper.toResponse(AddressSearchResult.outsideCoverage());

        assertThat(response.result()).isEqualTo(AddressSearchResultKind.OUTSIDE_COVERAGE);
        assertThat(response.addresses()).isEmpty();
    }
}
