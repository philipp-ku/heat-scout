package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import de.myheatplan.adapters.shared.web.InvalidLocationException;
import de.myheatplan.domain.search.LocatedAddress;
import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.search.FindNearestAddress;
import de.myheatplan.usecases.search.NearestAddressDistance;
import de.myheatplan.usecases.search.NearestAddresses;
import de.myheatplan.usecases.shared.LookupLocation;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/**
 * Controller of {@code POST /api/v1/addresses/nearest} (#123, US-206): request → use case → response, with the real
 * use case and a fake port; no Spring context. An invalid point is rejected before the port is called, and the
 * exception message does not contain the coordinates (NFR-001, NFR-002).
 */
class NearestAddressControllerTest {

    private static final LocatedAddress RATHAUSMARKT_1 = new LocatedAddress(
            new Address(
                    City.HAMBURG,
                    "02;1;01;102;0102;R0530;1",
                    "Rathausmarkt",
                    1,
                    Optional.empty(),
                    "20095",
                    "Hamburg-Altstadt",
                    "Hamburg-Mitte"),
            new Wgs84Point(9.99302, 53.55073));

    private final List<LookupLocation> requestedLocations = new ArrayList<>();

    /** Criterion 1; the response has the location of the address, not the requested point. */
    @Test
    void given_a_point_near_an_address_when_finding_then_the_address_is_returned_with_its_own_location()
            throws ParseException {
        NearestAddressController controller = controllerFinding(Optional.of(RATHAUSMARKT_1));

        NearestAddressResponse response = controller.findNearest(request("Point", 9.99312, 53.55081));

        assertThat(response)
                .isEqualTo(new NearestAddressResponse(
                        NearestAddressResultKind.FOUND,
                        new FoundAddressResponse(
                                "Rathausmarkt 1, 20095 Hamburg",
                                "Rathausmarkt",
                                1,
                                null,
                                "20095",
                                "Hamburg-Altstadt",
                                City.HAMBURG,
                                new GeoJsonGeometry("Point", List.of(9.99302, 53.55073)))));
        assertThat(requestedLocations).hasSize(1);
        assertThat(new WKBReader().read(requestedLocations.getFirst().wkb()).getCoordinate())
                .isEqualTo(new Coordinate(9.99312, 53.55081));
    }

    /** Criterion 2. */
    @Test
    void given_a_point_without_an_address_nearby_when_finding_then_the_result_is_none_nearby_without_an_address() {
        NearestAddressController controller = controllerFinding(Optional.empty());

        NearestAddressResponse response = controller.findNearest(request("Point", 9.99312, 53.55081));

        assertThat(response).isEqualTo(new NearestAddressResponse(NearestAddressResultKind.NONE_NEARBY, null));
    }

    static Stream<NearestAddressRequest> invalidRequests() {
        return Stream.of(
                new NearestAddressRequest(null),
                request("Polygon", 13.47891, 52.43217),
                request("Point", 181.47891, 52.43217),
                request("Point", 13.47891, -91.43217),
                new NearestAddressRequest(new GeoJsonGeometry("Point", List.of(13.47891))),
                new NearestAddressRequest(new GeoJsonGeometry("Point", null)));
    }

    /** Criterion 5. */
    @ParameterizedTest
    @MethodSource("invalidRequests")
    void given_a_missing_or_invalid_point_when_finding_then_it_is_rejected_before_the_use_case_without_the_values(
            NearestAddressRequest request) {
        NearestAddressController controller = controllerFinding(Optional.of(RATHAUSMARKT_1));

        assertThatExceptionOfType(InvalidLocationException.class)
                .isThrownBy(() -> controller.findNearest(request))
                .satisfies(exception ->
                        assertThat(exception.getMessage()).isNotBlank().doesNotContain("47891", "43217"));
        assertThat(requestedLocations).isEmpty();
    }

    private NearestAddressController controllerFinding(Optional<LocatedAddress> result) {
        NearestAddresses addresses = (location, maximum) -> {
            requestedLocations.add(location);
            return result;
        };
        return new NearestAddressController(new FindNearestAddress(addresses, new NearestAddressDistance(50.0)));
    }

    private static NearestAddressRequest request(String type, double longitude, double latitude) {
        return new NearestAddressRequest(new GeoJsonGeometry(type, List.of(longitude, latitude)));
    }
}
