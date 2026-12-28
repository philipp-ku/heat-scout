package de.myheatplan.adapters.importing.berlin;

import static de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures.KEY_RATHAUSSTRASSE_15;
import static de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures.KEY_WERDERSTRASSE_20;
import static de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures.KEY_WERDERSTRASSE_20A;
import static de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures.RATHAUSSTRASSE_15_EASTING;
import static de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures.RATHAUSSTRASSE_15_NORTHING;
import static de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures.TYPE_NAME;
import static de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures.member;
import static de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures.page;
import static de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures.replaceOnce;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.adapters.importing.DataSourcesDocument;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.adapters.importing.wfs.WfsStubServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.importing.AddressSource;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.ImportedAddress;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/**
 * Unit test of the Berlin address source (DS-BER-02, #69, US-201) against a local stub that serves recorded GML
 * pages of {@code adressen_rbs:adressen_rbs}: paging sorted by {@code adr_ident}, the mapping of the WFS attributes to
 * an {@link Address} at this boundary (#69 criterion 4), the hand-over of each page as one batch, and features with
 * a missing required value reported as anomalies and skipped.
 */
class BerlinAddressSourceTest {

    private static final int PAGE_SIZE = 2;
    private static final List<String> MAPPED_ATTRIBUTES =
            List.of("adr_ident", "strnam", "hausnr", "hausnrz", "postleit", "ot_name", "bez_name", "geom");

    /** Reason of an anomaly for a present but invalid value, analogous to {@link SourceAnomaly#MISSING}. */
    private static final String INVALID = "invalid";

    private final WfsFeatureParser parser = new WfsFeatureParser("adressen_rbs", "adr_ident", "geom", 25833);
    private WfsStubServer stub;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    // --- license and attribution match docs/data-sources.md (#52) ---

    @Test
    void given_the_description_then_its_source_id_is_ds_ber_02() {
        assertThat(BerlinAddressSource.DESCRIPTION.sourceId())
                .isEqualTo(BerlinAddressSource.SOURCE_ID)
                .isEqualTo("DS-BER-02");
    }

    /** The data set of this source in {@code data_version} (#119). */
    @Test
    void given_the_description_then_its_data_set_is_addresses() {
        assertThat(BerlinAddressSource.DESCRIPTION.dataSet()).isEqualTo(DataSet.ADDRESSES);
    }

    @Test
    void given_the_description_then_license_and_attribution_match_the_ds_ber_02_row_in_the_data_sources() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-BER-02");

        assertThat(BerlinAddressSource.DESCRIPTION.license().id()).isEqualTo(documented.licenseId());
        assertThat(BerlinAddressSource.DESCRIPTION.license().name()).isEqualTo(documented.licenseName());
        assertThat(BerlinAddressSource.DESCRIPTION.license().url()).isEqualTo(documented.licenseUrl());
        assertThat(BerlinAddressSource.DESCRIPTION.attributionText()).isEqualTo(documented.attributionText());
    }

    @Test
    void given_a_berlin_address_source_then_it_implements_the_address_source_port() {
        assertThat(sourceServing(twoPages())).isInstanceOf(AddressSource.class);
    }

    // --- #69 criterion 1 and 4: mapping of all fields ---

    @Test
    void given_the_recorded_rathausstrasse_15_when_read_then_all_wfs_attributes_are_mapped_to_the_address()
            throws ParseException {
        List<ImportedAddress> addresses = readAll(sourceServing(twoPages()));

        ImportedAddress rathaus = withKey(addresses, KEY_RATHAUSSTRASSE_15);
        assertThat(rathaus.address())
                .isEqualTo(new Address(
                        City.BERLIN,
                        KEY_RATHAUSSTRASSE_15,
                        "Rathausstraße",
                        15,
                        Optional.empty(),
                        "10178",
                        "Mitte",
                        "Mitte"));
        assertThat(rathaus.geometry().srid()).isEqualTo(25833);
        Geometry point = new WKBReader().read(rathaus.geometry().wkb());
        assertThat(point).isInstanceOf(Point.class);
        assertThat(point.getCoordinate())
                .isEqualTo(new Coordinate(RATHAUSSTRASSE_15_EASTING, RATHAUSSTRASSE_15_NORTHING));
    }

    @Test
    void given_an_address_without_hausnrz_element_when_read_then_its_suffix_is_empty() {
        List<ImportedAddress> addresses = readAll(sourceServing(twoPages()));

        assertThat(withKey(addresses, KEY_WERDERSTRASSE_20).address().houseNumberSuffix())
                .isEmpty();
    }

    @Test
    void given_an_address_with_hausnrz_a_when_read_then_its_suffix_is_a() {
        List<ImportedAddress> addresses = readAll(sourceServing(twoPages()));

        Address werder20a = withKey(addresses, KEY_WERDERSTRASSE_20A).address();
        assertThat(werder20a.houseNumber()).isEqualTo(20);
        assertThat(werder20a.houseNumberSuffix()).contains("A");
        assertThat(werder20a.street()).isEqualTo("Werderstraße");
        assertThat(werder20a.postcode()).isEqualTo("13587");
        assertThat(werder20a.district()).isEqualTo("Hakenfelde");
        assertThat(werder20a.borough()).isEqualTo("Spandau");
    }

    @Test
    void given_three_recorded_addresses_when_read_then_all_are_returned_in_adr_ident_order_without_anomalies() {
        List<ImportedAddress> addresses = new ArrayList<>();

        List<SourceAnomaly> anomalies = sourceServing(twoPages()).read(addresses::addAll);

        assertThat(addresses)
                .extracting(imported -> imported.address().sourceKey())
                .containsExactly(KEY_WERDERSTRASSE_20, KEY_WERDERSTRASSE_20A, KEY_RATHAUSSTRASSE_15);
        assertThat(anomalies).isEmpty();
    }

    // --- missing required value: anomaly and skipped ---

    @ParameterizedTest
    @ValueSource(strings = {"strnam", "hausnr", "postleit", "ot_name", "bez_name"})
    void given_a_feature_without_a_required_value_when_read_then_it_is_skipped_and_reported_as_missing(
            String attribute) {
        String rathausWithoutValue = withoutElement(member(KEY_RATHAUSSTRASSE_15), attribute);
        Map<Integer, String> pages = Map.of(
                0, page("3", List.of(member(KEY_WERDERSTRASSE_20), member(KEY_WERDERSTRASSE_20A))),
                2, page("3", List.of(rathausWithoutValue)));
        List<ImportedAddress> addresses = new ArrayList<>();

        List<SourceAnomaly> anomalies = sourceServing(pages).read(addresses::addAll);

        assertThat(addresses)
                .extracting(imported -> imported.address().sourceKey())
                .containsExactly(KEY_WERDERSTRASSE_20, KEY_WERDERSTRASSE_20A);
        assertThat(anomalies)
                .containsExactly(new SourceAnomaly(KEY_RATHAUSSTRASSE_15, attribute, SourceAnomaly.MISSING));
    }

    @Test
    void given_a_feature_without_geometry_when_read_then_it_is_skipped_and_its_geometry_is_reported_as_missing() {
        String rathausWithoutGeometry = withoutGeometry(member(KEY_RATHAUSSTRASSE_15));
        Map<Integer, String> pages = Map.of(
                0, page("3", List.of(member(KEY_WERDERSTRASSE_20), member(KEY_WERDERSTRASSE_20A))),
                2, page("3", List.of(rathausWithoutGeometry)));
        List<ImportedAddress> addresses = new ArrayList<>();

        List<SourceAnomaly> anomalies = sourceServing(pages).read(addresses::addAll);

        assertThat(addresses)
                .extracting(imported -> imported.address().sourceKey())
                .containsExactly(KEY_WERDERSTRASSE_20, KEY_WERDERSTRASSE_20A);
        assertThat(anomalies)
                .containsExactly(
                        new SourceAnomaly(KEY_RATHAUSSTRASSE_15, BerlinAddressSource.GEOMETRY, SourceAnomaly.MISSING));
    }

    // --- invalid value (#69, approved for PR #80): anomaly and skipped instead of aborting the import ---

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({"hausnr, 12x", "hausnr, abc", "hausnr, 0", "postleit, 1017"})
    void given_a_feature_with_an_invalid_value_when_read_then_it_is_skipped_and_reported_as_invalid(
            String attribute, String invalidValue) {
        Map<Integer, String> pages = pagesWithRathausValue(attribute, invalidValue);
        List<ImportedAddress> addresses = new ArrayList<>();

        List<SourceAnomaly> anomalies = sourceServing(pages).read(addresses::addAll);

        assertThat(addresses)
                .extracting(imported -> imported.address().sourceKey())
                .containsExactly(KEY_WERDERSTRASSE_20, KEY_WERDERSTRASSE_20A);
        assertThat(anomalies).containsExactly(new SourceAnomaly(KEY_RATHAUSSTRASSE_15, attribute, INVALID));
    }

    @Test
    void given_an_invalid_value_in_the_middle_of_a_page_when_read_then_the_other_features_of_that_page_are_delivered() {
        String werder20aWithInvalidHouseNumber = withValue(member(KEY_WERDERSTRASSE_20A), "hausnr", "abc");
        Map<Integer, String> pages = Map.of(
                0, page("3", List.of(member(KEY_WERDERSTRASSE_20), werder20aWithInvalidHouseNumber)),
                2, page("3", List.of(member(KEY_RATHAUSSTRASSE_15))));
        List<List<String>> batches = new ArrayList<>();

        List<SourceAnomaly> anomalies = sourceServing(pages)
                .read(batch -> batches.add(batch.stream()
                        .map(imported -> imported.address().sourceKey())
                        .toList()));

        assertThat(batches).containsExactly(List.of(KEY_WERDERSTRASSE_20), List.of(KEY_RATHAUSSTRASSE_15));
        assertThat(anomalies).containsExactly(new SourceAnomaly(KEY_WERDERSTRASSE_20A, "hausnr", INVALID));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({"hausnr, 12x", "postleit, 1017"})
    void given_an_invalid_value_when_reported_then_the_anomaly_names_no_street_and_no_raw_value(
            String attribute, String invalidValue) {
        Map<Integer, String> pages = pagesWithRathausValue(attribute, invalidValue);

        List<SourceAnomaly> anomalies = sourceServing(pages).read(batch -> {});

        assertThat(anomalies).singleElement().satisfies(anomaly -> {
            assertThat(anomaly.areaKey()).isEqualTo(KEY_RATHAUSSTRASSE_15);
            assertThat(anomaly.field()).isEqualTo(attribute);
            assertThat(anomaly.value()).isEqualTo(INVALID);
            assertThat(anomaly.toString())
                    .doesNotContain("Rathausstraße")
                    .doesNotContain(invalidValue)
                    .doesNotContain("10178");
        });
    }

    // --- paging sorted by adr_ident with only the needed attributes ---

    @Test
    void given_three_addresses_and_page_size_two_when_read_then_two_pages_are_requested_sorted_by_adr_ident() {
        readAll(sourceServing(twoPages()));

        assertThat(stub.requests()).extracting(StubRequest::startIndex).containsExactly(0, 2);
        assertThat(stub.requests()).allSatisfy(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo(TYPE_NAME);
            assertThat(request.parameter("SORTBY")).isEqualTo("adr_ident ASC");
            assertThat(request.parameter("COUNT")).isEqualTo(String.valueOf(PAGE_SIZE));
            assertThat(Arrays.asList(request.parameter("PROPERTYNAME").split(",")))
                    .containsAll(MAPPED_ATTRIBUTES);
        });
    }

    // --- #69 decision 4: each page is handed over as one batch ---

    @Test
    void given_two_pages_when_read_then_each_page_is_handed_over_as_one_batch_before_the_next_page_is_requested() {
        AddressSource source = sourceServing(twoPages());
        List<List<String>> batches = new ArrayList<>();
        List<Integer> requestsAtHandOver = new ArrayList<>();

        source.read(batch -> {
            batches.add(batch.stream()
                    .map(imported -> imported.address().sourceKey())
                    .toList());
            requestsAtHandOver.add(stub.requests().size());
        });

        assertThat(batches)
                .containsExactly(List.of(KEY_WERDERSTRASSE_20, KEY_WERDERSTRASSE_20A), List.of(KEY_RATHAUSSTRASSE_15));
        assertThat(requestsAtHandOver).containsExactly(1, 2);
    }

    // --- paging consistency ---

    @Test
    void given_number_matched_changes_between_pages_when_read_then_it_fails() {
        AddressSource source = sourceServing(Map.of(
                0, page("3", List.of(member(KEY_WERDERSTRASSE_20), member(KEY_WERDERSTRASSE_20A))),
                2, page("4", List.of(member(KEY_RATHAUSSTRASSE_15)))));

        assertThatThrownBy(() -> source.read(batch -> {})).hasMessageContaining("numberMatched");
    }

    @Test
    void given_the_wfs_answers_http_500_when_read_then_it_fails_and_hands_over_nothing() {
        stub = WfsStubServer.start(request -> StubResponse.status(500, ""));
        AddressSource source = source();
        List<ImportedAddress> addresses = new ArrayList<>();

        assertThatThrownBy(() -> source.read(addresses::addAll)).hasMessageContaining("500");
        assertThat(addresses).isEmpty();
    }

    // --- constructor ---

    @Test
    void given_a_null_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BerlinAddressSource(null, parser));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        BerlinWfsClient client =
                new BerlinWfsClient(BerlinWfsSettings.defaults(), WfsStubServer.httpClient(), "adr_ident");

        assertThatNullPointerException().isThrownBy(() -> new BerlinAddressSource(client, null));
    }

    // --- helpers ---

    /** Page 1 with Werderstraße 20 and 20 A, page 2 with Rathausstraße 15; numberMatched 3. */
    private static Map<Integer, String> twoPages() {
        return Map.of(
                0, page("3", List.of(member(KEY_WERDERSTRASSE_20), member(KEY_WERDERSTRASSE_20A))),
                2, page("3", List.of(member(KEY_RATHAUSSTRASSE_15))));
    }

    private AddressSource sourceServing(Map<Integer, String> pagesByStartIndex) {
        stub = WfsStubServer.start(byStartIndex(pagesByStartIndex));
        return source();
    }

    private BerlinAddressSource source() {
        BerlinWfsClient client = new BerlinWfsClient(
                new BerlinWfsSettings(stub.baseUrl(), PAGE_SIZE, Duration.ofSeconds(5)),
                WfsStubServer.httpClient(),
                "adr_ident");
        return new BerlinAddressSource(client, parser);
    }

    /** Serves the page for the requested STARTINDEX; any other STARTINDEX is answered with HTTP 404. */
    private static Function<StubRequest, StubResponse> byStartIndex(Map<Integer, String> pagesByStartIndex) {
        return request -> {
            String body = pagesByStartIndex.get(request.startIndex());
            return body == null ? StubResponse.status(404, "unexpected STARTINDEX") : StubResponse.ok(body);
        };
    }

    private static List<ImportedAddress> readAll(AddressSource source) {
        List<ImportedAddress> addresses = new ArrayList<>();
        source.read(addresses::addAll);
        return addresses;
    }

    private static ImportedAddress withKey(List<ImportedAddress> addresses, String key) {
        return addresses.stream()
                .filter(imported -> imported.address().sourceKey().equals(key))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no address with adr_ident " + key));
    }

    /** Werderstraße 20 and 20 A on page 1, Rathausstraße 15 with the given attribute value on page 2. */
    private static Map<Integer, String> pagesWithRathausValue(String attribute, String value) {
        return Map.of(
                0, page("3", List.of(member(KEY_WERDERSTRASSE_20), member(KEY_WERDERSTRASSE_20A))),
                2, page("3", List.of(withValue(member(KEY_RATHAUSSTRASSE_15), attribute, value))));
    }

    /** Replaces the value of the given attribute element of a recorded member. */
    private static String withValue(String member, String attribute, String value) {
        String start = "<adressen_rbs:" + attribute + ">";
        String end = "</adressen_rbs:" + attribute + ">";
        int from = member.indexOf(start);
        assertThat(from).as("precondition: member has %s", attribute).isNotNegative();
        int to = member.indexOf(end, from) + end.length();
        return replaceOnce(member, member.substring(from, to), start + value + end);
    }

    /** Removes the geom element with its point, including its lines, from a recorded member. */
    private static String withoutGeometry(String member) {
        String start = "      <adressen_rbs:geom>";
        String end = "</adressen_rbs:geom>\n";
        int from = member.indexOf(start);
        assertThat(from).as("precondition: member has geom").isNotNegative();
        int to = member.indexOf(end, from) + end.length();
        return replaceOnce(member, member.substring(from, to), "");
    }

    /** Removes the element of the given attribute, including its line, from a recorded member. */
    private static String withoutElement(String member, String attribute) {
        String start = "      <adressen_rbs:" + attribute + ">";
        int from = member.indexOf(start);
        int to = member.indexOf("\n", from) + 1;
        assertThat(from).as("precondition: member has %s", attribute).isNotNegative();
        return replaceOnce(member, member.substring(from, to), "");
    }
}
