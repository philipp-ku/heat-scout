package de.myheatplan.adapters.search.postgis;

import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.BERLIN_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.square;
import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.search.postgis.AddressFixtures.LocatedAddress;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.adapters.shared.postgis.PostgisSchema;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostGIS integration test of the coverage check of the address search (#71 criterion 3, decision 5, Q-023, US-204):
 * the covered postcodes are those of the active address versions of both cities, taken from the index, not from a
 * list. Versions that are not active and heat supply versions do not count.
 */
@Testcontainers
class JdbcCoveredPostcodesTest {

    private static final String BERLIN_ADDRESSES = "DS-BER-02";
    private static final String HAMBURG_ADDRESSES = "DS-HH-05";

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static DataSource dataSource;
    private static AddressFixtures fixtures;

    private JdbcCoveredPostcodes coveredPostcodes;

    @BeforeAll
    static void createSchema() {
        PostgisSchema.apply(POSTGIS);
        dataSource = new DriverManagerDataSource(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
        fixtures = new AddressFixtures(dataSource);
    }

    @BeforeEach
    void cleanTables() {
        fixtures.deleteAll();
        coveredPostcodes = new JdbcCoveredPostcodes(JdbcClient.create(dataSource));
    }

    @Test
    void given_postcodes_of_active_Berlin_and_Hamburg_addresses_when_checking_them_then_none_is_uncovered() {
        activeAddresses();

        assertThat(coveredPostcodes.uncovered(Set.of("10117", "20095"))).isEmpty();
    }

    @Test
    void given_a_postcode_that_is_not_in_the_index_when_checking_it_then_it_is_uncovered() {
        activeAddresses();

        assertThat(coveredPostcodes.uncovered(Set.of("80331"))).containsExactly("80331");
    }

    @Test
    void given_covered_and_uncovered_postcodes_when_checking_them_then_only_the_uncovered_are_returned() {
        activeAddresses();

        assertThat(coveredPostcodes.uncovered(Set.of("10117", "80331", "20095", "50667")))
                .containsExactlyInAnyOrder("80331", "50667");
    }

    @Test
    void given_postcodes_only_in_versions_that_are_not_active_when_checking_them_then_they_are_uncovered() {
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "IMPORTING", List.of(berlin("Neue Straße", "15569")));
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "SUPERSEDED", List.of(berlin("Alte Straße", "13587")));
        fixtures.insertVersionWith(HAMBURG_ADDRESSES, "FAILED", List.of(hamburg("Kaputtweg", "22999")));
        activeAddresses();

        assertThat(coveredPostcodes.uncovered(Set.of("15569", "13587", "22999", "10117")))
                .containsExactlyInAnyOrder("15569", "13587", "22999");
    }

    @Test
    void given_an_active_heat_supply_version_but_no_active_address_version_when_checking_then_nothing_is_covered() {
        HeatSupplyAreaFixtures areas = new HeatSupplyAreaFixtures(dataSource);
        long heatSupplyVersion = areas.insertVersion("DS-BER-01", "ACTIVE");
        areas.insertArea(heatSupplyVersion, heatSupplyArea(), square(390000.0, 5819000.0, 2000.0), BERLIN_SRID);
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "SUPERSEDED", List.of(berlin("Unter den Linden", "10117")));

        assertThat(coveredPostcodes.uncovered(Set.of("10117"))).containsExactly("10117");
    }

    @Test
    void given_no_postcodes_when_checking_then_none_is_uncovered() {
        activeAddresses();

        assertThat(coveredPostcodes.uncovered(Set.of())).isEmpty();
    }

    private void activeAddresses() {
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "ACTIVE", List.of(berlin("Unter den Linden", "10117")));
        fixtures.insertVersionWith(HAMBURG_ADDRESSES, "ACTIVE", List.of(hamburg("Rathausmarkt", "20095")));
    }

    private static LocatedAddress berlin(String street, String postcode) {
        return new LocatedAddress(
                new Address(City.BERLIN, street + postcode, street, 1, Optional.empty(), postcode, "Mitte", "Mitte"),
                13.39,
                52.51);
    }

    private static LocatedAddress hamburg(String street, String postcode) {
        return new LocatedAddress(
                new Address(
                        City.HAMBURG,
                        street + postcode,
                        street,
                        1,
                        Optional.empty(),
                        postcode,
                        "Hamburg-Altstadt",
                        "Hamburg-Mitte"),
                9.99,
                53.55);
    }

    private static HeatSupplyArea heatSupplyArea() {
        return new HeatSupplyArea(
                City.BERLIN,
                new SourceReference("DS-BER-01", "0011000011000001"),
                List.of(new SupplyStatement(
                        StatementKind.STATUS_QUO,
                        Year.of(2025),
                        HeatSupplyCategory.DECENTRALISED,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty())));
    }
}
