package de.myheatplan.adapters.search.postgis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import de.myheatplan.adapters.search.postgis.AddressFixtures.LocatedAddress;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.adapters.shared.postgis.PostgisSchema;
import de.myheatplan.domain.search.AddressMatch;
import de.myheatplan.domain.shared.Wgs84Point;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.address.AddressSearchText;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostGIS integration test of the candidate query of the address search (#71 criteria 1 and 2, decision 1): trigram
 * similarity ({@code strict_word_similarity}, operator {@code <<%}) between the normalised query and the stored
 * search text of the active address versions of both cities, with the threshold set for the transaction only;
 * addresses that contain every word of the text first (#84), then most similar first, then addresses that start with
 * the text, ties by street, numeric house number, suffix (none first) and postcode; limited. The cities of the query
 * filter the candidates; an empty set means all cities (decision 4 as changed on 2026-12-22: city filter instead of
 * the city name in the search text). Addresses are written through {@link AddressFixtures} with
 * {@code AddressSearchText.of}, so their search text has no city name; the schema is applied without Liquibase.
 */
@Testcontainers
class JdbcAddressCandidatesTest {

    private static final String BERLIN_ADDRESSES = "DS-BER-02";
    private static final String HAMBURG_ADDRESSES = "DS-HH-05";
    private static final Set<City> ALL_CITIES = Set.of();
    private static final double THRESHOLD = 0.5;
    private static final int LIMIT = 10;
    private static final double SIMILARITY_TOLERANCE = 1e-6;
    private static final String TRIGRAM_INDEX = "address_search_text_idx";

    /** Numbered street of #84; its words are far apart in "str 55 4 13127 franzoesisch buchholz". */
    private static final LocatedAddress STREET_55_NUMBER_4 = berlin("Straße 55", 4, "13127", "Französisch Buchholz");

    private static final LocatedAddress STREET_4_NUMBER_55 = berlin("Straße 4", 55, "13127", "Französisch Buchholz");
    private static final int COMPETITORS = 60;
    private static final int POOL = 50;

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
            9.99302,
            53.55073);
    private static final LocatedAddress RATHAUSMARKT_5 = hamburg("Rathausmarkt", 5, "20095", "Hamburg-Altstadt");
    private static final LocatedAddress TORSTRASSE_1_HAMBURG = hamburg("Torstraße", 1, "22041", "Wandsbek");
    private static final LocatedAddress TORSTRASSE_1_BERLIN = berlin("Torstraße", 1, "10119", "Mitte");
    private static final LocatedAddress RATHAUSSTRASSE_15 = berlin("Rathausstraße", 15, "10178", "Mitte");
    private static final LocatedAddress MUELLERSTRASSE_5 = berlin("Müllerstraße", 5, "13353", "Wedding");
    private static final LocatedAddress WEISSENSEER_WEG_12 =
            berlin("Weißenseer Weg", 12, "13055", "Alt-Hohenschönhausen");
    private static final LocatedAddress FRIEDRICHSTRASSE_50 = berlin("Friedrichstraße", 50, "10117", "Mitte");

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static DataSource dataSource;
    private static JdbcClient jdbc;
    private static AddressFixtures fixtures;

    private JdbcAddressCandidates candidates;

    @BeforeAll
    static void createSchema() {
        PostgisSchema.apply(POSTGIS);
        dataSource = new DriverManagerDataSource(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
        jdbc = JdbcClient.create(dataSource);
        fixtures = new AddressFixtures(dataSource);
    }

    @BeforeEach
    void cleanTables() {
        fixtures.deleteAll();
        candidates = new JdbcAddressCandidates(
                JdbcClient.create(dataSource), new TransactionTemplate(new DataSourceTransactionManager(dataSource)));
    }

    // --- criterion 1: exact address with all fields and its location in EPSG:4326 ---

    @Test
    void given_the_exact_address_when_searching_then_it_comes_first_with_all_fields_its_point_and_similarity_1() {
        activeHamburg(RATHAUSMARKT_1, RATHAUSMARKT_5);

        List<AddressMatch> result = candidates.search("rathausmarkt 1", ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result).isNotEmpty();
        AddressMatch first = result.getFirst();
        assertThat(first.address()).isEqualTo(RATHAUSMARKT_1.address());
        assertThat(first.location()).isEqualTo(new Wgs84Point(9.99302, 53.55073));
        assertThat(first.similarity()).isCloseTo(1.0, within(SIMILARITY_TOLERANCE));
    }

    @Test
    void given_an_address_with_suffix_when_searching_then_the_suffix_is_read_back() {
        LocatedAddress unterDenLinden2a = berlin("Unter den Linden", 2, Optional.of("A"), "10117", "Mitte");
        activeBerlin(unterDenLinden2a);

        List<AddressMatch> result = candidates.search("unter den linden 2a", ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result).extracting(AddressMatch::address).containsExactly(unterDenLinden2a.address());
    }

    // --- criterion 2: typos and common variants ---

    @Test
    void given_a_small_typo_when_searching_then_the_address_is_found_with_a_similarity_below_1() {
        activeHamburg(RATHAUSMARKT_1);

        List<AddressMatch> result = candidates.search("rathausmrkt 1", ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result).singleElement().satisfies(match -> {
            assertThat(match.address()).isEqualTo(RATHAUSMARKT_1.address());
            assertThat(match.similarity()).isBetween(THRESHOLD, 0.99);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"Müllerstraße 5", "Muellerstrasse 5", "Müllerstr. 5", "muellerstr 5", "MÜLLERSTRASSE 5"})
    void given_umlaut_and_strasse_variants_when_searching_the_normalised_text_then_the_address_is_found(String input) {
        activeBerlin(MUELLERSTRASSE_5, RATHAUSSTRASSE_15);

        List<AddressMatch> result = candidates.search(AddressSearchText.normalize(input), ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result).first().satisfies(match -> {
            assertThat(match.address()).isEqualTo(MUELLERSTRASSE_5.address());
            assertThat(match.similarity()).isCloseTo(1.0, within(SIMILARITY_TOLERANCE));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"Weißenseer Weg 12", "Weissenseer Weg 12"})
    void given_sharp_s_or_ss_when_searching_the_normalised_text_then_the_address_is_found(String input) {
        activeBerlin(WEISSENSEER_WEG_12);

        List<AddressMatch> result = candidates.search(AddressSearchText.normalize(input), ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result).extracting(AddressMatch::address).containsExactly(WEISSENSEER_WEG_12.address());
    }

    // --- city filter (decision 4 as changed on 2026-12-22) ---

    @Test
    void given_the_same_street_and_number_in_both_cities_when_searching_all_cities_then_both_are_found_by_postcode() {
        activeBerlin(TORSTRASSE_1_BERLIN);
        activeHamburg(TORSTRASSE_1_HAMBURG);

        List<AddressMatch> result = candidates.search("torstr 1", ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result)
                .extracting(AddressMatch::address)
                .containsExactly(TORSTRASSE_1_BERLIN.address(), TORSTRASSE_1_HAMBURG.address());
        assertThat(result)
                .extracting(AddressMatch::similarity)
                .allSatisfy(similarity -> assertThat(similarity).isCloseTo(1.0, within(SIMILARITY_TOLERANCE)));
    }

    @Test
    void given_the_city_filter_Berlin_when_searching_then_only_the_Berlin_address_is_found() {
        activeBerlin(TORSTRASSE_1_BERLIN);
        activeHamburg(TORSTRASSE_1_HAMBURG);

        List<AddressMatch> result = candidates.search("torstr 1", Set.of(City.BERLIN), THRESHOLD, LIMIT);

        assertThat(result).extracting(AddressMatch::address).containsExactly(TORSTRASSE_1_BERLIN.address());
    }

    @Test
    void given_the_city_filter_Hamburg_when_searching_then_only_the_Hamburg_address_is_found() {
        activeBerlin(TORSTRASSE_1_BERLIN);
        activeHamburg(TORSTRASSE_1_HAMBURG);

        List<AddressMatch> result = candidates.search("torstr 1", Set.of(City.HAMBURG), THRESHOLD, LIMIT);

        assertThat(result).extracting(AddressMatch::address).containsExactly(TORSTRASSE_1_HAMBURG.address());
    }

    @Test
    void given_the_city_filter_with_both_cities_when_searching_then_the_addresses_of_both_are_found() {
        activeBerlin(TORSTRASSE_1_BERLIN);
        activeHamburg(TORSTRASSE_1_HAMBURG);

        List<AddressMatch> result = candidates.search("torstr 1", Set.of(City.BERLIN, City.HAMBURG), THRESHOLD, LIMIT);

        assertThat(result)
                .extracting(AddressMatch::address)
                .containsExactly(TORSTRASSE_1_BERLIN.address(), TORSTRASSE_1_HAMBURG.address());
    }

    @Test
    void given_a_city_filter_when_the_limit_is_reached_by_the_other_city_then_the_filtered_city_is_still_found() {
        activeBerlin(IntStream.rangeClosed(1, 5)
                .mapToObj(number -> berlin("Torstraße", number, "10119", "Mitte"))
                .toArray(LocatedAddress[]::new));
        activeHamburg(TORSTRASSE_1_HAMBURG);

        List<AddressMatch> result = candidates.search("torstr", Set.of(City.HAMBURG), THRESHOLD, 2);

        assertThat(result).extracting(AddressMatch::address).containsExactly(TORSTRASSE_1_HAMBURG.address());
    }

    @Test
    void given_stored_addresses_when_searching_then_their_search_text_has_no_city_name() {
        activeBerlin(TORSTRASSE_1_BERLIN);
        activeHamburg(TORSTRASSE_1_HAMBURG);

        assertThat(jdbc.sql("SELECT search_text FROM address ORDER BY id")
                        .query(String.class)
                        .list())
                .containsExactly("torstr 1 10119 mitte", "torstr 1 22041 wandsbek");
    }

    // --- only active versions ---

    @Test
    void given_versions_that_are_importing_superseded_failed_and_active_when_searching_then_only_active_counts() {
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "IMPORTING", List.of(berlin("Torstraße", 2, "10119", "Mitte")));
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "SUPERSEDED", List.of(berlin("Torstraße", 3, "10119", "Mitte")));
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "FAILED", List.of(berlin("Torstraße", 4, "10119", "Mitte")));
        activeBerlin(TORSTRASSE_1_BERLIN);

        List<AddressMatch> result = candidates.search("torstr", ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result).extracting(AddressMatch::address).containsExactly(TORSTRASSE_1_BERLIN.address());
    }

    @Test
    void given_a_version_switch_when_searching_again_then_the_addresses_of_the_new_active_version_are_found() {
        long oldVersion = activeBerlin(TORSTRASSE_1_BERLIN);
        assertThat(candidates.search("torstr", ALL_CITIES, THRESHOLD, LIMIT))
                .extracting(AddressMatch::address)
                .containsExactly(TORSTRASSE_1_BERLIN.address());
        LocatedAddress torstrasse2 = berlin("Torstraße", 2, "10119", "Mitte");

        long newVersion = fixtures.insertVersionWith(BERLIN_ADDRESSES, "IMPORTING", List.of(torstrasse2));
        fixtures.setStatus(oldVersion, "SUPERSEDED");
        fixtures.setStatus(newVersion, "ACTIVE");

        assertThat(candidates.search("torstr", ALL_CITIES, THRESHOLD, LIMIT))
                .extracting(AddressMatch::address)
                .containsExactly(torstrasse2.address());
    }

    // --- threshold (decision 1) ---

    @Test
    void given_a_dissimilar_address_when_searching_with_threshold_0_5_then_it_is_not_returned() {
        activeBerlin(RATHAUSSTRASSE_15);
        activeHamburg(RATHAUSMARKT_1);

        List<AddressMatch> result = candidates.search("rathausmarkt 1", ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result).extracting(AddressMatch::address).containsExactly(RATHAUSMARKT_1.address());
    }

    @Test
    void given_a_dissimilar_address_when_searching_with_a_lower_threshold_then_it_is_returned_after_the_better_one() {
        activeBerlin(RATHAUSSTRASSE_15);
        activeHamburg(RATHAUSMARKT_1);

        List<AddressMatch> result = candidates.search("rathausmarkt 1", ALL_CITIES, 0.3, LIMIT);

        assertThat(result)
                .extracting(AddressMatch::address)
                .containsExactly(RATHAUSMARKT_1.address(), RATHAUSSTRASSE_15.address());
        assertThat(result.get(1).similarity()).isBetween(0.3, THRESHOLD);
    }

    @Test
    void given_a_search_with_a_high_threshold_when_searching_again_with_a_lower_one_then_the_lower_one_applies() {
        activeHamburg(RATHAUSMARKT_1);
        assertThat(candidates.search("rathausmrkt 1", ALL_CITIES, 0.9, LIMIT)).isEmpty();

        assertThat(candidates.search("rathausmrkt 1", ALL_CITIES, THRESHOLD, LIMIT))
                .extracting(AddressMatch::address)
                .containsExactly(RATHAUSMARKT_1.address());
    }

    // --- limit and ordering ---

    @Test
    void given_more_matches_than_the_limit_when_searching_then_only_the_first_up_to_the_limit_are_returned() {
        activeBerlin(IntStream.rangeClosed(1, 12)
                .mapToObj(number -> berlin("Unter den Linden", number, "10117", "Mitte"))
                .toArray(LocatedAddress[]::new));

        List<AddressMatch> result = candidates.search("unter den linden", ALL_CITIES, THRESHOLD, 5);

        assertThat(result).extracting(match -> match.address().houseNumber()).containsExactly(1, 2, 3, 4, 5);
    }

    @Test
    void given_different_similarities_when_searching_then_the_most_similar_comes_first() {
        activeHamburg(RATHAUSMARKT_5, RATHAUSMARKT_1);

        List<AddressMatch> result = candidates.search("rathausmarkt 1", ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result)
                .extracting(AddressMatch::address)
                .containsExactly(RATHAUSMARKT_1.address(), RATHAUSMARKT_5.address());
        assertThat(result.get(0).similarity()).isGreaterThan(result.get(1).similarity());
    }

    @Test
    void given_equal_similarities_when_searching_then_street_numeric_house_number_suffix_none_first_decide() {
        LocatedAddress unterDenLinden10 = berlin("Unter den Linden", 10, "10117", "Mitte");
        LocatedAddress unterDenLinden2a = berlin("Unter den Linden", 2, Optional.of("A"), "10117", "Mitte");
        LocatedAddress unterDenLinden2 = berlin("Unter den Linden", 2, "10117", "Mitte");
        LocatedAddress unterDenLinden1 = berlin("Unter den Linden", 1, "10117", "Mitte");
        activeBerlin(
                unterDenLinden10,
                RATHAUSSTRASSE_15,
                unterDenLinden2a,
                TORSTRASSE_1_BERLIN,
                unterDenLinden2,
                FRIEDRICHSTRASSE_50,
                unterDenLinden1);

        List<AddressMatch> result = candidates.search("10117 mitte", ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result)
                .extracting(AddressMatch::address)
                .containsExactly(
                        FRIEDRICHSTRASSE_50.address(),
                        unterDenLinden1.address(),
                        unterDenLinden2.address(),
                        unterDenLinden2a.address(),
                        unterDenLinden10.address(),
                        TORSTRASSE_1_BERLIN.address(),
                        RATHAUSSTRASSE_15.address());
    }

    @Test
    void given_no_similar_address_when_searching_then_the_result_is_empty() {
        activeBerlin(TORSTRASSE_1_BERLIN, FRIEDRICHSTRASSE_50);

        assertThat(candidates.search("xylophonallee 3", ALL_CITIES, THRESHOLD, LIMIT))
                .isEmpty();
    }

    // --- addresses with every word of the text first (#84) ---

    /** #84 criterion 1; also: the word order does not matter. */
    @ParameterizedTest
    @ValueSource(strings = {"str 55 4 buchholz", "buchholz str 55 4", "4 buchholz str 55"})
    void given_more_similar_addresses_than_the_pool_when_one_has_every_word_then_it_comes_first(String text) {
        activeBerlin(withCompetitors(STREET_55_NUMBER_4));
        assertMoreSimilarAddresses(text, STREET_55_NUMBER_4, COMPETITORS);

        List<AddressMatch> result = candidates.search(text, ALL_CITIES, THRESHOLD, POOL);

        assertThat(result).hasSize(POOL);
        assertThat(result.getFirst().address()).isEqualTo(STREET_55_NUMBER_4.address());
    }

    /** #84 criterion 2. */
    @Test
    void given_more_similar_addresses_than_the_pool_when_two_have_every_word_then_both_come_first() {
        activeBerlin(withCompetitors(STREET_55_NUMBER_4, STREET_4_NUMBER_55));
        assertMoreSimilarAddresses("str 55 4 buchholz", STREET_55_NUMBER_4, COMPETITORS);
        assertMoreSimilarAddresses("str 55 4 buchholz", STREET_4_NUMBER_55, COMPETITORS);

        List<AddressMatch> result = candidates.search("str 55 4 buchholz", ALL_CITIES, THRESHOLD, POOL);

        assertThat(result)
                .extracting(AddressMatch::address)
                .startsWith(STREET_4_NUMBER_55.address(), STREET_55_NUMBER_4.address());
    }

    /** "Berliner Straße 41" also has every word of "str 41 41" and the same similarity. */
    @Test
    void given_more_addresses_with_every_word_than_the_pool_when_one_starts_with_the_text_then_it_comes_first() {
        LocatedAddress street41Number41 = berlin("Straße 41", 41, "13129", "Blankenburg");
        activeBerlin(Stream.concat(
                        IntStream.rangeClosed(1, COMPETITORS)
                                .mapToObj(number -> berlin("Berliner Straße", 41, "" + (10100 + number), "Mitte")),
                        Stream.of(street41Number41))
                .toArray(LocatedAddress[]::new));

        List<AddressMatch> result = candidates.search("str 41 41", ALL_CITIES, THRESHOLD, POOL);

        assertThat(result).hasSize(POOL);
        assertThat(result.getFirst().address()).isEqualTo(street41Number41.address());
        assertThat(result.get(1).similarity()).isEqualTo(result.getFirst().similarity());
    }

    /** "str 41 4" starts with "str 4", but not in whole words, so the street name decides. */
    @Test
    void given_an_address_that_starts_with_the_text_only_within_a_word_when_searching_then_it_gets_no_preference() {
        LocatedAddress street41 = berlin("Straße 41", 4, "13129", "Blankenburg");
        LocatedAddress alteStrasse4 = berlin("Alte Straße", 4, "13129", "Blankenburg");
        activeBerlin(street41, alteStrasse4);

        List<AddressMatch> result = candidates.search("str 4", ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result)
                .extracting(AddressMatch::address)
                .containsExactly(alteStrasse4.address(), street41.address());
    }

    /** The numbers "155" and "55a" contain "55" only as a part of the word; all other words of the text are there. */
    @Test
    void given_a_word_that_is_only_part_of_another_word_when_searching_then_it_does_not_count_as_contained() {
        LocatedAddress number155 = berlin("Buchholzer Straße", 155, "13156", "Buchholz");
        LocatedAddress number55a = berlin("Buchholzer Straße", 55, Optional.of("A"), "13156", "Buchholz");
        activeBerlin(number155, number55a, STREET_55_NUMBER_4);
        assertMoreSimilarAddresses("str 55 buchholz", STREET_55_NUMBER_4, 2);

        List<AddressMatch> result = candidates.search("str 55 buchholz", ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result)
                .extracting(AddressMatch::address)
                .containsExactly(STREET_55_NUMBER_4.address(), number55a.address(), number155.address());
    }

    @Test
    void given_no_address_with_every_word_when_searching_then_the_most_similar_comes_first_as_before() {
        LocatedAddress number50 = berlin("Buchholzer Straße", 50, "13156", "Niederschönhausen");
        LocatedAddress number54 = berlin("Buchholzer Straße", 54, "13156", "Niederschönhausen");
        LocatedAddress number55 = berlin("Buchholzer Straße", 55, "13156", "Niederschönhausen");
        LocatedAddress number55a = berlin("Buchholzer Straße", 55, Optional.of("A"), "13156", "Niederschönhausen");
        activeBerlin(number54, number55a, number50, number55);

        List<AddressMatch> result = candidates.search("str 55 4 buchholz", ALL_CITIES, THRESHOLD, LIMIT);

        assertThat(result)
                .extracting(AddressMatch::address)
                .containsExactly(number55.address(), number55a.address(), number50.address(), number54.address());
    }

    @Test
    void given_an_address_with_every_word_in_another_city_when_searching_with_a_city_filter_then_it_is_not_found() {
        activeBerlin(withCompetitors(STREET_55_NUMBER_4));
        activeHamburg(hamburg("Straße 55", 4, "21244", "Buchholz"));

        List<AddressMatch> result = candidates.search("str 55 4 buchholz", Set.of(City.BERLIN), THRESHOLD, POOL);

        assertThat(result).extracting(match -> match.address().city()).containsOnly(City.BERLIN);
        assertThat(result.getFirst().address()).isEqualTo(STREET_55_NUMBER_4.address());
    }

    @Test
    void given_an_address_with_every_word_in_a_superseded_version_when_searching_then_it_is_not_found() {
        fixtures.insertVersionWith(BERLIN_ADDRESSES, "SUPERSEDED", List.of(STREET_55_NUMBER_4));
        activeBerlin(withCompetitors());

        List<AddressMatch> result = candidates.search("str 55 4 buchholz", ALL_CITIES, THRESHOLD, POOL);

        assertThat(result).hasSize(POOL).extracting(AddressMatch::address).doesNotContain(STREET_55_NUMBER_4.address());
    }

    // --- index usage (decision 1) ---

    /**
     * The query uses the trigram GIN index of #69. Sequential scans are disabled for new sessions of the test
     * database, so the planner must use an index if the query allows one; the usage counter of the index proves it.
     * With small tables (tried up to 20,000 rows) the planner prefers the btree on the data version, so the active
     * version gets 100,000 filler addresses and fresh statistics, closer to the real index (about 700,000 addresses).
     */
    @Test
    void given_sequential_scans_disabled_when_searching_then_the_trigram_index_is_used() throws InterruptedException {
        long berlinVersion = activeBerlin(TORSTRASSE_1_BERLIN);
        insertFillerAddresses(berlinVersion, 100_000);
        activeHamburg(RATHAUSMARKT_1);
        jdbc.sql("ANALYZE address").update();
        long scansBefore = indexScans(TRIGRAM_INDEX);

        jdbc.sql("ALTER DATABASE " + POSTGIS.getDatabaseName() + " SET enable_seqscan = off")
                .update();
        try {
            assertThat(candidates.search("rathausmarkt 1", ALL_CITIES, THRESHOLD, LIMIT))
                    .extracting(AddressMatch::address)
                    .containsExactly(RATHAUSMARKT_1.address());
        } finally {
            jdbc.sql("ALTER DATABASE " + POSTGIS.getDatabaseName() + " RESET enable_seqscan")
                    .update();
        }

        assertThat(awaitIndexScansAbove(TRIGRAM_INDEX, scansBefore))
                .as("scans of %s", TRIGRAM_INDEX)
                .isGreaterThan(scansBefore);
    }

    // --- helpers ---

    /** The addresses plus "Buchholzer Straße 1" to "60", which resemble the texts of #84 more than they do. */
    private static LocatedAddress[] withCompetitors(LocatedAddress... addresses) {
        return Stream.concat(
                        IntStream.rangeClosed(1, COMPETITORS)
                                .mapToObj(number -> berlin("Buchholzer Straße", number, "13156", "Niederschönhausen")),
                        Stream.of(addresses))
                .toArray(LocatedAddress[]::new);
    }

    /** Guards the test data: exactly {@code count} stored addresses are more similar to the text than the address. */
    private static void assertMoreSimilarAddresses(String text, LocatedAddress address, int count) {
        assertThat(jdbc.sql("""
                                SELECT count(*) FROM address
                                WHERE strict_word_similarity(:text, search_text) > strict_word_similarity(:text, :exact)
                                """)
                        .param("text", text)
                        .param("exact", AddressSearchText.of(address.address()))
                        .query(Integer.class)
                        .single())
                .as("addresses more similar to '%s' than the exact address", text)
                .isEqualTo(count);
    }

    private long activeBerlin(LocatedAddress... addresses) {
        return fixtures.insertVersionWith(BERLIN_ADDRESSES, "ACTIVE", List.of(addresses));
    }

    private long activeHamburg(LocatedAddress... addresses) {
        return fixtures.insertVersionWith(HAMBURG_ADDRESSES, "ACTIVE", List.of(addresses));
    }

    /** Filler addresses "Teststraße 0" to "Teststraße 96" in one statement; their text is not part of any result. */
    private static void insertFillerAddresses(long versionId, int count) {
        jdbc.sql("""
                        INSERT INTO address (data_version_id, city, source_key, street, house_number, postcode,
                                             district, borough, search_text, geom)
                        SELECT ?, 'BERLIN', 'filler-' || n, 'Teststraße ' || (n % 97), n, '10115', 'Mitte', 'Mitte',
                               'teststr ' || (n % 97) || ' ' || n || ' 10115 mitte',
                               ST_SetSRID(ST_MakePoint(13.4, 52.5), 4326)
                        FROM generate_series(1, ?) AS n
                        """).param(versionId).param(count).update();
    }

    private long indexScans(String indexName) {
        return jdbc.sql("SELECT coalesce(sum(idx_scan), 0) FROM pg_stat_user_indexes WHERE indexrelname = ?")
                .param(indexName)
                .query(Long.class)
                .single();
    }

    /** Index statistics are flushed asynchronously when a session ends, so the counter is polled for 10 s. */
    private long awaitIndexScansAbove(String indexName, long previous) throws InterruptedException {
        long scans = indexScans(indexName);
        for (int attempt = 0; attempt < 100 && scans <= previous; attempt++) {
            Thread.sleep(100);
            scans = indexScans(indexName);
        }
        return scans;
    }

    private static LocatedAddress berlin(String street, int houseNumber, String postcode, String district) {
        return berlin(street, houseNumber, Optional.empty(), postcode, district);
    }

    private static LocatedAddress berlin(
            String street, int houseNumber, Optional<String> suffix, String postcode, String district) {
        return new LocatedAddress(
                new Address(
                        City.BERLIN,
                        street + " " + houseNumber + suffix.orElse("") + " " + postcode,
                        street,
                        houseNumber,
                        suffix,
                        postcode,
                        district,
                        "Mitte"),
                13.38 + houseNumber / 10_000.0,
                52.51);
    }

    private static LocatedAddress hamburg(String street, int houseNumber, String postcode, String district) {
        return new LocatedAddress(
                new Address(
                        City.HAMBURG,
                        street + " " + houseNumber + " " + postcode,
                        street,
                        houseNumber,
                        Optional.empty(),
                        postcode,
                        district,
                        "Hamburg-Mitte"),
                9.99 + houseNumber / 10_000.0,
                53.55);
    }
}
