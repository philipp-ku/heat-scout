package de.myheatplan.adapters.search.postgis;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.search.postgis.AddressFixtures.LocatedAddress;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.adapters.shared.postgis.PostgisSchema;
import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import de.myheatplan.adapters.shared.web.LookupLocationMapper;
import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.search.NearestAddressDistance;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostGIS integration test of the nearest address (#123 criteria 1 to 4, US-206): smallest distance in metres on the
 * spheroid among the active address versions of both cities, up to and including the maximum distance; addresses at
 * the same distance in the fixed order street, numeric house number, suffix (none first), postcode, source key. The
 * points of the addresses are given in EPSG:4326 through {@link AddressFixtures}; the schema is applied without
 * Liquibase.
 */
@Testcontainers
class JdbcNearestAddressesTest {

    private static final String BERLIN_ADDRESSES = "DS-BER-02";
    private static final String HAMBURG_ADDRESSES = "DS-HH-05";
    private static final NearestAddressDistance FIFTY_METRES = new NearestAddressDistance(50.0);

    /** The requested point in Berlin; there one degree is about 67.9 km to the east and 111.3 km to the north. */
    private static final double LONGITUDE = 13.4;

    private static final double LATITUDE = 52.5;
    private static final double ONE_MICROMETRE = 1e-6;
    private static final String GEOGRAPHY_INDEX = "address_geog_idx";

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static JdbcClient jdbc;
    private static AddressFixtures fixtures;

    private JdbcNearestAddresses addresses;

    @BeforeAll
    static void createSchema() {
        PostgisSchema.apply(POSTGIS);
        DataSource dataSource =
                new DriverManagerDataSource(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
        jdbc = JdbcClient.create(dataSource);
        fixtures = new AddressFixtures(dataSource);
    }

    @BeforeEach
    void cleanTables() {
        fixtures.deleteAll();
        addresses = new JdbcNearestAddresses(jdbc);
    }

    // --- criterion 1: the smallest distance in metres ---

    @Test
    void given_several_addresses_within_the_maximum_when_searching_then_the_nearest_is_returned_with_all_fields() {
        LocatedAddress nearest = new LocatedAddress(
                new Address(
                        City.BERLIN,
                        "0000000002",
                        "Werderstraße",
                        20,
                        Optional.of("A"),
                        "13587",
                        "Hakenfelde",
                        "Spandau"),
                LONGITUDE + 0.0001,
                LATITUDE);
        activeBerlin(berlinAt("Ahornweg", 1, 0.0003, 0), nearest, berlinAt("Ahornweg", 2, -0.0002, 0));

        assertThat(nearest(FIFTY_METRES))
                .contains(new de.myheatplan.domain.search.LocatedAddress(
                        nearest.address(), new Wgs84Point(LONGITUDE + 0.0001, LATITUDE)));
    }

    /** East: 0.0005 degrees, about 34 m. North: only 0.0004 degrees, but about 45 m. */
    @Test
    void given_an_address_nearer_in_degrees_but_farther_in_metres_when_searching_then_the_one_nearer_in_metres_wins() {
        LocatedAddress east = berlinAt("Ostweg", 1, 0.0005, 0);
        LocatedAddress north = berlinAt("Nordweg", 1, 0, 0.0004);
        activeBerlin(north, east);

        assertThat(nearestAddress(FIFTY_METRES)).contains(east.address());
    }

    /** About 40.00 m to the north and 40.05 m to the east; on a sphere the eastern address would be the nearer one. */
    @Test
    void given_two_addresses_ordered_differently_on_a_sphere_when_searching_then_the_distance_on_the_spheroid_counts() {
        LocatedAddress north = berlinAt("Nordweg", 1, 0, 0.00035946);
        LocatedAddress east = berlinAt("Ostweg", 1, 0.00058975, 0);
        assertThat(metresTo(north, true)).as("north on the spheroid").isLessThan(metresTo(east, true));
        assertThat(metresTo(north, false)).as("north on a sphere").isGreaterThan(metresTo(east, false));
        activeBerlin(east, north);

        assertThat(nearestAddress(FIFTY_METRES)).contains(north.address());
    }

    @Test
    void given_addresses_in_both_cities_when_searching_in_each_city_then_the_address_of_that_city_is_returned() {
        LocatedAddress berlin = berlinAt("Torstraße", 1, 0.0001, 0);
        LocatedAddress hamburg = new LocatedAddress(address(City.HAMBURG, "Rathausmarkt", 1), 9.99302, 53.55073);
        activeBerlin(berlin);
        fixtures.insertVersionWith(HAMBURG_ADDRESSES, "ACTIVE", List.of(hamburg));

        assertThat(nearestAddress(FIFTY_METRES)).contains(berlin.address());
        assertThat(nearestTo(9.99312, 53.55073, FIFTY_METRES).map(de.myheatplan.domain.search.LocatedAddress::address))
                .contains(hamburg.address());
    }

    // --- criterion 2: the maximum distance ---

    /** {@code ST_Distance} rounds to 10 nm, {@code ST_DWithin} does not, so the limit is tested within 1 µm. */
    @Test
    void given_an_address_exactly_at_the_maximum_distance_when_searching_then_it_is_returned() {
        LocatedAddress address = berlinAt("Ahornweg", 1, 0.0004, 0.0002);
        activeBerlin(address);

        assertThat(nearestAddress(new NearestAddressDistance(metresTo(address, true) + ONE_MICROMETRE)))
                .contains(address.address());
    }

    @Test
    void given_an_address_just_outside_the_maximum_distance_when_searching_then_nothing_is_returned() {
        LocatedAddress address = berlinAt("Ahornweg", 1, 0.0004, 0.0002);
        activeBerlin(address);

        assertThat(nearest(new NearestAddressDistance(metresTo(address, true) - ONE_MICROMETRE)))
                .isEmpty();
    }

    @Test
    void given_an_empty_address_index_when_searching_then_nothing_is_returned() {
        assertThat(nearest(FIFTY_METRES)).isEmpty();
    }

    // --- criterion 3: fixed order at the same distance ---

    /**
     * All addresses have the same point. The first of the expected order is found and removed until none is left, so
     * every part of the order decides once; the insertion order must not matter.
     */
    @ParameterizedTest(name = "inserted in reverse order: {0}")
    @ValueSource(booleans = {false, true})
    void given_addresses_on_the_same_point_when_searching_then_street_number_suffix_postcode_and_key_decide(
            boolean reversed) {
        List<LocatedAddress> expectedOrder = List.of(
                samePoint("key-6", "Ahornweg", 2, Optional.empty(), "10115"),
                samePoint("key-7", "Ahornweg", 2, Optional.empty(), "10115"),
                samePoint("key-5", "Ahornweg", 2, Optional.empty(), "10117"),
                samePoint("key-4", "Ahornweg", 2, Optional.of("A"), "10115"),
                samePoint("key-3", "Ahornweg", 2, Optional.of("B"), "10115"),
                samePoint("key-2", "Ahornweg", 10, Optional.empty(), "10115"),
                samePoint("key-1", "Birkenweg", 1, Optional.empty(), "10115"));

        for (int first = 0; first < expectedOrder.size(); first++) {
            List<LocatedAddress> remaining = expectedOrder.subList(first, expectedOrder.size());
            fixtures.deleteAll();
            fixtures.insertVersionWith(BERLIN_ADDRESSES, "ACTIVE", reversed ? remaining.reversed() : remaining);

            assertThat(nearestAddress(FIFTY_METRES))
                    .as("first of the remaining %s addresses", remaining.size())
                    .contains(expectedOrder.get(first).address());
        }
    }

    // --- criterion 4: only active versions ---

    @Test
    void given_nearer_addresses_in_versions_that_are_not_active_when_searching_then_the_active_one_is_returned() {
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "SUPERSEDED", List.of(berlinAt("Altweg", 1, 0, 0)));
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "IMPORTING", List.of(berlinAt("Neuweg", 1, 0, 0)));
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "FAILED", List.of(berlinAt("Fehlweg", 1, 0, 0)));
        LocatedAddress active = berlinAt("Torstraße", 1, 0.0005, 0);
        activeBerlin(active);

        assertThat(nearestAddress(FIFTY_METRES)).contains(active.address());
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUPERSEDED", "IMPORTING", "FAILED"})
    void given_only_addresses_of_a_version_that_is_not_active_when_searching_then_nothing_is_returned(String status) {
        fixtures.insertVersionWith(BERLIN_ADDRESSES, status, List.of(berlinAt("Altweg", 1, 0, 0)));

        assertThat(nearest(FIFTY_METRES)).isEmpty();
    }

    // --- helpers ---

    private Optional<Address> nearestAddress(NearestAddressDistance maximum) {
        return nearest(maximum).map(de.myheatplan.domain.search.LocatedAddress::address);
    }

    private Optional<de.myheatplan.domain.search.LocatedAddress> nearest(NearestAddressDistance maximum) {
        return nearestTo(LONGITUDE, LATITUDE, maximum);
    }

    private Optional<de.myheatplan.domain.search.LocatedAddress> nearestTo(
            double longitude, double latitude, NearestAddressDistance maximum) {
        return addresses.nearest(
                new LookupLocationMapper().toLookupLocation(new GeoJsonGeometry("Point", List.of(longitude, latitude))),
                maximum);
    }

    /**
     * The query uses the geography index. Among addresses spread over the city any other index would read far more
     * rows; sequential scans are disabled for new sessions of the test database. The usage counter of the index proves it.
     */
    @Test
    void given_many_addresses_and_no_sequential_scans_when_searching_then_the_geography_index_is_used()
            throws InterruptedException {
        LocatedAddress[] spread = IntStream.rangeClosed(1, 2000)
                .mapToObj(number ->
                        berlinAt("Ahornweg", number, ((number - 1) % 50) * 0.002, ((number - 1) / 50) * 0.002 + 0.0001))
                .toArray(LocatedAddress[]::new);
        activeBerlin(spread);
        jdbc.sql("ANALYZE address").update();
        long scansBefore = geographyIndexScans();

        jdbc.sql("ALTER DATABASE " + POSTGIS.getDatabaseName() + " SET enable_seqscan = off")
                .update();
        try {
            assertThat(nearestAddress(FIFTY_METRES)).isPresent();
        } finally {
            jdbc.sql("ALTER DATABASE " + POSTGIS.getDatabaseName() + " RESET enable_seqscan")
                    .update();
        }

        assertThat(awaitGeographyIndexScansAbove(scansBefore))
                .as("scans of %s", GEOGRAPHY_INDEX)
                .isGreaterThan(scansBefore);
    }

    private static long geographyIndexScans() {
        return jdbc.sql("SELECT coalesce(sum(idx_scan), 0) FROM pg_stat_user_indexes WHERE indexrelname = ?")
                .param(GEOGRAPHY_INDEX)
                .query(Long.class)
                .single();
    }

    /** Index statistics are flushed asynchronously when a session ends, so the counter is polled for 10 s. */
    private static long awaitGeographyIndexScansAbove(long previous) throws InterruptedException {
        long scans = geographyIndexScans();
        for (int attempt = 0; attempt < 100 && scans <= previous; attempt++) {
            Thread.sleep(100);
            scans = geographyIndexScans();
        }
        return scans;
    }

    /** Distance between the requested point in Berlin and the address, on the spheroid or on a sphere. */
    private static double metresTo(LocatedAddress address, boolean spheroid) {
        return jdbc.sql("""
                        SELECT ST_Distance(ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography,
                                           ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?)
                        """)
                .params(LONGITUDE, LATITUDE, address.longitude(), address.latitude(), spheroid)
                .query(Double.class)
                .single();
    }

    private static void activeBerlin(LocatedAddress... addresses) {
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "ACTIVE", List.of(addresses));
    }

    /** An address with the given offsets in degrees from the requested point in Berlin. */
    private static LocatedAddress berlinAt(String street, int houseNumber, double east, double north) {
        return new LocatedAddress(address(City.BERLIN, street, houseNumber), LONGITUDE + east, LATITUDE + north);
    }

    private static LocatedAddress samePoint(
            String sourceKey, String street, int houseNumber, Optional<String> suffix, String postcode) {
        return new LocatedAddress(
                new Address(City.BERLIN, sourceKey, street, houseNumber, suffix, postcode, "Mitte", "Mitte"),
                LONGITUDE + 0.0001,
                LATITUDE);
    }

    private static Address address(City city, String street, int houseNumber) {
        return new Address(
                city, street + " " + houseNumber, street, houseNumber, Optional.empty(), "10115", "Mitte", "Mitte");
    }
}
