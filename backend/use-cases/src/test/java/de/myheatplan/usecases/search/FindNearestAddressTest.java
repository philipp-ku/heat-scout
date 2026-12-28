package de.myheatplan.usecases.search;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.search.LocatedAddress;
import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.shared.LookupLocation;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Use case of the nearest address (#123 criteria 1 and 2, US-206): asks the port for the nearest address of the
 * location within the configured maximum distance. The port is a fake; no database.
 */
class FindNearestAddressTest {

    private static final LookupLocation LOCATION = new LookupLocation(new byte[] {1, 1, 0, 0, 0, 7});
    private static final NearestAddressDistance MAXIMUM = new NearestAddressDistance(50.0);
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

    @Test
    void given_a_location_when_finding_then_the_port_gets_the_location_and_the_configured_maximum_distance() {
        FakeNearestAddresses addresses = new FakeNearestAddresses(Optional.empty());

        new FindNearestAddress(addresses, MAXIMUM).find(LOCATION);

        assertThat(addresses.location).isEqualTo(LOCATION);
        assertThat(addresses.maximum).isEqualTo(MAXIMUM);
    }

    @Test
    void given_an_address_within_the_maximum_distance_when_finding_then_it_is_returned() {
        FakeNearestAddresses addresses = new FakeNearestAddresses(Optional.of(RATHAUSMARKT_1));

        assertThat(new FindNearestAddress(addresses, MAXIMUM).find(LOCATION)).contains(RATHAUSMARKT_1);
    }

    @Test
    void given_no_address_within_the_maximum_distance_when_finding_then_the_result_is_empty() {
        FakeNearestAddresses addresses = new FakeNearestAddresses(Optional.empty());

        assertThat(new FindNearestAddress(addresses, MAXIMUM).find(LOCATION)).isEmpty();
    }

    /** Fake port: returns a fixed address and records the arguments of the last call. */
    private static final class FakeNearestAddresses implements NearestAddresses {

        private final Optional<LocatedAddress> result;
        private LookupLocation location;
        private NearestAddressDistance maximum;

        private FakeNearestAddresses(Optional<LocatedAddress> result) {
            this.result = result;
        }

        @Override
        public Optional<LocatedAddress> nearest(LookupLocation location, NearestAddressDistance maximum) {
            this.location = location;
            this.maximum = maximum;
            return result;
        }
    }
}
