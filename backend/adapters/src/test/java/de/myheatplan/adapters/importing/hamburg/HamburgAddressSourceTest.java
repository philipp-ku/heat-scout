package de.myheatplan.adapters.importing.hamburg;

import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_ABBESTRASSE_44_HTH;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_ALLERMOEHER_DEICH_33;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_CUXHAVENER_STRASSE_84_HTH;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_GAZELLENKAMP_74_A;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_0_PAV_2A;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_1;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_11;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_17;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_1_A_BAHNHOF;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_2;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_3;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.RATHAUSMARKT_1_EASTING;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.RATHAUSMARKT_1_NORTHING;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.boroughCollection;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.boroughHits;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.featureCollection;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.hits;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.isAddressRequest;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.isBoroughRequest;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.isHits;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.load;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.member;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.members;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.responder;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.withValue;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.withoutElement;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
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
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedAddress;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import javax.xml.namespace.QName;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/**
 * Unit test of the Hamburg address source (DS-HH-05, #70, US-201) against a local stub that serves recorded GML
 * responses of {@code dog:Hauskoordinaten} and {@code dog:Regierungsbezirke} of {@code HH_WFS_DOG}: the structured
 * address fields are mapped to an {@link Address} (criteria 1 and 2 as amended), the borough name comes from the
 * names loaded at the start of each run, features with missing or invalid values are skipped and reported as
 * anomalies without raw values, the streamed response is handed over in batches (criterion 3), and the number of
 * parsed features must equal the hits count.
 */
class HamburgAddressSourceTest {

    private static final int BATCH_SIZE = 2;
    private static final String DOG = "http://www.adv-online.de/namespaces/adv/dog";
    private static final String ISO19112 = "http://www.opengis.net/iso19112";
    private static final List<String> PROPERTY_NAMES = List.of(
            "iso19112:position",
            "dog:hausschluessel",
            "dog:strassenname",
            "dog:hausnummer",
            "dog:hausnummernzusatz",
            "dog:postleitzahl",
            "dog:ortsteilname",
            "dog:regierungsbezirk");
    private static final String ATTRIBUTION =
            "Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung";

    @TempDir
    private Path downloadDirectory;

    private WfsStubServer stub;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    // --- criterion 5: license and attribution (US-105) ---

    /** The data set of this source in {@code data_version} (#119). */
    @Test
    void given_the_description_then_its_data_set_is_addresses() {
        assertThat(HamburgAddressSource.DESCRIPTION.dataSet()).isEqualTo(DataSet.ADDRESSES);
    }

    @Test
    void given_the_description_then_it_has_the_dl_de_by_license_and_the_exact_attribution() {
        assertThat(HamburgAddressSource.SOURCE_ID).isEqualTo("DS-HH-05");
        assertThat(HamburgAddressSource.DESCRIPTION.sourceId()).isEqualTo("DS-HH-05");
        assertThat(HamburgAddressSource.DESCRIPTION.license().id()).isEqualTo("dl-de/by-2-0");
        assertThat(HamburgAddressSource.DESCRIPTION.license().name())
                .isEqualTo("Datenlizenz Deutschland – Namensnennung – Version 2.0");
        assertThat(HamburgAddressSource.DESCRIPTION.license().url())
                .isEqualTo(URI.create("https://www.govdata.de/dl-de/by-2-0"));
        assertThat(HamburgAddressSource.DESCRIPTION.attributionText()).contains(ATTRIBUTION);
    }

    @Test
    void given_the_description_then_license_and_attribution_match_the_ds_hh_05_row_in_the_data_sources() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-HH-05");

        assertThat(HamburgAddressSource.DESCRIPTION.license().id()).isEqualTo(documented.licenseId());
        assertThat(HamburgAddressSource.DESCRIPTION.license().name()).isEqualTo(documented.licenseName());
        assertThat(HamburgAddressSource.DESCRIPTION.license().url()).isEqualTo(documented.licenseUrl());
        assertThat(HamburgAddressSource.DESCRIPTION.attributionText()).isEqualTo(documented.attributionText());
    }

    @Test
    void given_the_constants_then_they_name_the_hamburg_address_layer() {
        assertThat(HamburgAddressSource.TYPE_NAME).isEqualTo("dog:Hauskoordinaten");
        assertThat(HamburgAddressSource.SOURCE_NAMESPACE).isEqualTo(DOG);
        assertThat(HamburgAddressSource.GEOMETRY).isEqualTo(new QName(ISO19112, "position"));
        assertThat(HamburgAddressSource.ADDRESS_KEY).isEqualTo("hausschluessel");
        assertThat(HamburgAddressSource.SOURCE_SRID).isEqualTo(25832);
        assertThat(HamburgAddressSource.PROPERTY_NAMES).containsExactlyInAnyOrderElementsOf(PROPERTY_NAMES);
    }

    @Test
    void given_a_hamburg_address_source_then_it_implements_the_address_source_port() {
        assertThat(sourceServing(members(KEY_RATHAUSMARKT_1))).isInstanceOf(AddressSource.class);
    }

    // --- criteria 1 and 2: mapping of the structured fields ---

    @Test
    void given_the_recorded_rathausmarkt_1_when_read_then_all_structured_fields_are_mapped_to_the_address()
            throws ParseException {
        List<ImportedAddress> addresses = readAll(sourceServing(members(KEY_RATHAUSMARKT_1)));

        ImportedAddress rathaus = withKey(addresses, KEY_RATHAUSMARKT_1);
        assertThat(rathaus.address())
                .isEqualTo(new Address(
                        City.HAMBURG,
                        KEY_RATHAUSMARKT_1,
                        "Rathausmarkt",
                        1,
                        Optional.empty(),
                        "20095",
                        "Hamburg-Altstadt",
                        "Hamburg-Mitte"));
        assertThat(rathaus.geometry().srid()).isEqualTo(25832);
        Geometry point = new WKBReader().read(rathaus.geometry().wkb());
        assertThat(point).isInstanceOf(Point.class);
        assertThat(point.getCoordinate()).isEqualTo(new Coordinate(RATHAUSMARKT_1_EASTING, RATHAUSMARKT_1_NORTHING));
    }

    @Test
    void given_suffix_a_when_read_then_it_is_upper_case_and_the_borough_is_eimsbuettel() {
        Address address = withKey(readAll(sourceServing(members(KEY_GAZELLENKAMP_74_A))), KEY_GAZELLENKAMP_74_A)
                .address();

        assertThat(address)
                .isEqualTo(new Address(
                        City.HAMBURG,
                        KEY_GAZELLENKAMP_74_A,
                        "Gazellenkamp",
                        74,
                        Optional.of("A"),
                        "22529",
                        "Lokstedt",
                        "Eimsbüttel"));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({KEY_RATHAUSMARKT_1_A_BAHNHOF + ", A BAHNHOF", KEY_ABBESTRASSE_44_HTH + ", HTH"})
    void given_a_multi_character_suffix_when_read_then_it_is_kept_as_delivered_in_upper_case(
            String key, String expectedSuffix) {
        Address address = withKey(readAll(sourceServing(members(key))), key).address();

        assertThat(address.houseNumberSuffix()).contains(expectedSuffix);
    }

    @Test
    void given_an_irregular_geographic_identifier_when_read_then_the_address_comes_from_the_structured_fields() {
        String member = member(KEY_CUXHAVENER_STRASSE_84_HTH);
        assertThat(member).as("precondition: recorded irregular identifier").contains("(OT hthbruch)");

        Address address = withKey(readAll(sourceServing(List.of(member))), KEY_CUXHAVENER_STRASSE_84_HTH)
                .address();

        assertThat(address)
                .isEqualTo(new Address(
                        City.HAMBURG,
                        KEY_CUXHAVENER_STRASSE_84_HTH,
                        "Cuxhavener Straße",
                        84,
                        Optional.of("HTH"),
                        "21149",
                        "Hausbruch",
                        "Hamburg-Harburg"));
    }

    @Test
    void given_an_identifier_without_street_and_postcode_when_read_then_the_address_comes_from_the_structured_fields() {
        Address address = withKey(readAll(sourceServing(members(KEY_ALLERMOEHER_DEICH_33))), KEY_ALLERMOEHER_DEICH_33)
                .address();

        assertThat(address)
                .isEqualTo(new Address(
                        City.HAMBURG,
                        KEY_ALLERMOEHER_DEICH_33,
                        "Allermöher Deich",
                        33,
                        Optional.empty(),
                        "21037",
                        "Allermöhe",
                        "Bergedorf"));
    }

    @Test
    void given_the_geographic_identifier_when_reading_then_it_is_never_requested() {
        readAll(sourceServing(members(KEY_RATHAUSMARKT_1)));

        assertThat(stub.requests().stream().filter(HamburgAddressWfsFixtures::isAddressRequest))
                .hasSize(2)
                .allSatisfy(request -> {
                    assertThat(Arrays.asList(request.parameter("PROPERTYNAME").split(",")))
                            .containsExactlyInAnyOrderElementsOf(PROPERTY_NAMES)
                            .doesNotContain("iso19112:geographicIdentifier");
                    assertThat(request.parameters())
                            .doesNotContainKeys("COUNT", "STARTINDEX", "SORTBY", "OUTPUTFORMAT");
                });
    }

    // --- borough names loaded in every run (decision 4 as amended) ---

    @Test
    void given_borough_names_served_by_the_wfs_when_read_then_the_borough_is_the_loaded_name() {
        List<String> renamed = new ArrayList<>(HamburgAddressWfsFixtures.boroughMembers());
        renamed.set(0, withValue(renamed.get(0), "iso19112:geographicIdentifier", "Mitte (renamed)"));
        stub = WfsStubServer.start(
                responder(boroughCollection(renamed), featureCollection(members(KEY_RATHAUSMARKT_1))));

        List<ImportedAddress> addresses = readAll(source());

        assertThat(withKey(addresses, KEY_RATHAUSMARKT_1).address().borough()).isEqualTo("Mitte (renamed)");
    }

    @Test
    void given_a_read_when_it_runs_then_the_borough_names_are_loaded_once_before_the_address_download() {
        readAll(sourceServing(members(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_2)));

        List<StubRequest> requests = stub.requests();
        assertThat(requests).hasSize(4);
        assertThat(requests.subList(0, 2))
                .allSatisfy(request -> assertThat(isBoroughRequest(request)).isTrue());
        assertThat(requests.subList(2, 4))
                .allSatisfy(request -> assertThat(isAddressRequest(request)).isTrue());
        assertThat(requests.stream().filter(request -> isBoroughRequest(request) && !isHits(request)))
                .hasSize(1);
    }

    @Test
    void given_a_failing_borough_load_when_read_then_it_fails_before_any_batch_and_before_the_address_download() {
        stub = WfsStubServer.start(request -> isBoroughRequest(request)
                ? StubResponse.status(500, "")
                : responder(members(KEY_RATHAUSMARKT_1)).apply(request));
        List<List<ImportedAddress>> batches = new ArrayList<>();

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> source().read(batches::add));
        assertThat(batches).isEmpty();
        assertThat(stub.requests()).noneMatch(HamburgAddressWfsFixtures::isAddressRequest);
    }

    @Test
    void given_a_code_that_is_not_among_the_loaded_boroughs_when_read_then_it_is_skipped_and_reported_as_invalid() {
        List<String> addressMembers =
                List.of(withValue(member(KEY_RATHAUSMARKT_1), "dog:regierungsbezirk", "8"), member(KEY_RATHAUSMARKT_2));
        List<ImportedAddress> addresses = new ArrayList<>();

        List<SourceAnomaly> anomalies = sourceServing(addressMembers).read(addresses::addAll);

        assertThat(keysOf(addresses)).containsExactly(KEY_RATHAUSMARKT_2);
        assertThat(anomalies)
                .containsExactly(new SourceAnomaly(KEY_RATHAUSMARKT_1, "regierungsbezirk", SourceAnomaly.INVALID));
    }

    // --- criterion 2: missing values are anomalies, the feature is skipped ---

    @ParameterizedTest
    @ValueSource(
            strings = {
                "dog:strassenname",
                "dog:hausnummer",
                "dog:postleitzahl",
                "dog:ortsteilname",
                "dog:regierungsbezirk"
            })
    void given_a_feature_without_a_required_field_when_read_then_it_is_skipped_and_reported_as_missing(String element) {
        List<String> addressMembers = List.of(
                member(KEY_RATHAUSMARKT_2),
                withoutElement(member(KEY_RATHAUSMARKT_1), element),
                member(KEY_RATHAUSMARKT_3));
        List<ImportedAddress> addresses = new ArrayList<>();

        List<SourceAnomaly> anomalies = sourceServing(addressMembers).read(addresses::addAll);

        assertThat(keysOf(addresses)).containsExactly(KEY_RATHAUSMARKT_2, KEY_RATHAUSMARKT_3);
        assertThat(anomalies)
                .containsExactly(new SourceAnomaly(KEY_RATHAUSMARKT_1, localName(element), SourceAnomaly.MISSING));
    }

    @Test
    void given_a_feature_without_position_when_read_then_it_is_skipped_and_its_position_is_reported_as_missing() {
        List<String> addressMembers =
                List.of(member(KEY_RATHAUSMARKT_2), withoutElement(member(KEY_RATHAUSMARKT_1), "iso19112:position"));
        List<ImportedAddress> addresses = new ArrayList<>();

        List<SourceAnomaly> anomalies = sourceServing(addressMembers).read(addresses::addAll);

        assertThat(keysOf(addresses)).containsExactly(KEY_RATHAUSMARKT_2);
        assertThat(anomalies).containsExactly(new SourceAnomaly(KEY_RATHAUSMARKT_1, "position", SourceAnomaly.MISSING));
    }

    // --- criterion 2: invalid values are anomalies, the feature is skipped ---

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({
        "dog:hausnummer, 0",
        "dog:hausnummer, 12a",
        "dog:postleitzahl, 2009",
        "dog:ortsteilname, Hamburg-Altstadt",
        "dog:ortsteilname, 'Hamburg-Altstadt,OT 102'",
        "dog:ortsteilname, ',OT 0102'",
        "dog:regierungsbezirk, 8"
    })
    void given_a_feature_with_an_invalid_value_when_read_then_it_is_skipped_and_reported_as_invalid(
            String element, String invalidValue) {
        List<String> addressMembers = List.of(
                member(KEY_RATHAUSMARKT_2),
                withValue(member(KEY_RATHAUSMARKT_1), element, invalidValue),
                member(KEY_RATHAUSMARKT_3));
        List<ImportedAddress> addresses = new ArrayList<>();

        List<SourceAnomaly> anomalies = sourceServing(addressMembers).read(addresses::addAll);

        assertThat(keysOf(addresses)).containsExactly(KEY_RATHAUSMARKT_2, KEY_RATHAUSMARKT_3);
        assertThat(anomalies)
                .containsExactly(new SourceAnomaly(KEY_RATHAUSMARKT_1, localName(element), SourceAnomaly.INVALID));
    }

    @Test
    void given_the_recorded_feature_with_house_number_0_when_read_then_it_is_skipped_and_the_others_are_delivered() {
        List<ImportedAddress> addresses = new ArrayList<>();

        List<SourceAnomaly> anomalies = sourceServing(
                        members(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_0_PAV_2A, KEY_RATHAUSMARKT_11))
                .read(addresses::addAll);

        assertThat(keysOf(addresses)).containsExactly(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_11);
        assertThat(anomalies)
                .containsExactly(new SourceAnomaly(KEY_RATHAUSMARKT_0_PAV_2A, "hausnummer", SourceAnomaly.INVALID));
    }

    @ParameterizedTest(name = "{0} = {1}")
    @CsvSource({"dog:hausnummer, 12a", "dog:postleitzahl, 2009", "dog:ortsteilname, 'Hamburg-Altstadt,OT 102'"})
    void given_an_invalid_value_when_reported_then_the_anomaly_names_no_street_postcode_district_or_raw_value(
            String element, String invalidValue) {
        List<String> addressMembers = List.of(withValue(member(KEY_RATHAUSMARKT_1), element, invalidValue));

        List<SourceAnomaly> anomalies = sourceServing(addressMembers).read(batch -> {});

        assertThat(anomalies).singleElement().satisfies(anomaly -> {
            assertThat(anomaly.field()).isEqualTo(localName(element));
            assertThat(anomaly.value()).isEqualTo(SourceAnomaly.INVALID);
            assertThat(anomaly.toString())
                    .doesNotContain("Rathausmarkt")
                    .doesNotContain("20095")
                    .doesNotContain("Hamburg-Altstadt")
                    .doesNotContain(invalidValue);
        });
    }

    // --- criterion 3: streamed response handed over in batches ---

    @Test
    void given_five_addresses_and_batch_size_two_when_read_then_batches_of_two_two_and_one_arrive_in_document_order() {
        List<List<String>> batches = new ArrayList<>();

        sourceServing(members(
                        KEY_RATHAUSMARKT_1,
                        KEY_RATHAUSMARKT_11,
                        KEY_RATHAUSMARKT_17,
                        KEY_RATHAUSMARKT_3,
                        KEY_RATHAUSMARKT_2))
                .read(batch -> batches.add(keysOf(batch)));

        assertThat(batches)
                .containsExactly(
                        List.of(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_11),
                        List.of(KEY_RATHAUSMARKT_17, KEY_RATHAUSMARKT_3),
                        List.of(KEY_RATHAUSMARKT_2));
    }

    @Test
    void given_exactly_batch_size_addresses_when_read_then_one_batch_and_no_empty_batch_arrives() {
        List<List<String>> batches = new ArrayList<>();

        sourceServing(members(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_11)).read(batch -> batches.add(keysOf(batch)));

        assertThat(batches).containsExactly(List.of(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_11));
    }

    @Test
    void given_twice_the_batch_size_when_read_then_two_full_batches_and_no_empty_batch_arrive() {
        List<List<String>> batches = new ArrayList<>();

        sourceServing(members(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_11, KEY_RATHAUSMARKT_17, KEY_RATHAUSMARKT_3))
                .read(batch -> batches.add(keysOf(batch)));

        assertThat(batches)
                .containsExactly(
                        List.of(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_11),
                        List.of(KEY_RATHAUSMARKT_17, KEY_RATHAUSMARKT_3));
    }

    @Test
    void given_a_read_when_it_returns_then_the_temp_file_is_deleted() {
        readAll(sourceServing(members(KEY_RATHAUSMARKT_1)));

        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_consumer_that_throws_when_read_then_its_exception_propagates_and_the_temp_file_is_deleted() {
        AddressSource source = sourceServing(members(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_11));
        IllegalStateException failure = new IllegalStateException("consumer failed");

        assertThatThrownBy(() -> source.read(batch -> {
                    throw failure;
                }))
                .isSameAs(failure);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    // --- count check against the hits request ---

    @Test
    void given_more_hits_than_parsed_features_when_read_then_it_fails() {
        stub = WfsStubServer.start(responder(
                load(HamburgAddressWfsFixtures.BOROUGHS),
                boroughHits("7"),
                featureCollection(members(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_11)),
                hits("3")));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> source().read(batch -> {}));
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_fewer_hits_than_parsed_features_when_read_then_it_fails() {
        stub = WfsStubServer.start(responder(
                load(HamburgAddressWfsFixtures.BOROUGHS),
                boroughHits("7"),
                featureCollection(members(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_11)),
                hits("1")));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> source().read(batch -> {}));
    }

    @Test
    void given_hits_that_count_the_skipped_feature_when_read_then_it_succeeds() {
        List<String> addressMembers = members(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_0_PAV_2A, KEY_RATHAUSMARKT_11);
        stub = WfsStubServer.start(responder(
                load(HamburgAddressWfsFixtures.BOROUGHS),
                boroughHits("7"),
                featureCollection(addressMembers),
                hits("3")));
        List<ImportedAddress> addresses = new ArrayList<>();

        List<SourceAnomaly> anomalies = source().read(addresses::addAll);

        assertThat(addresses).hasSize(2);
        assertThat(anomalies).hasSize(1);
    }

    @Test
    void given_hits_that_count_only_the_delivered_addresses_when_read_then_it_fails_as_skipped_features_count_too() {
        List<String> addressMembers = members(KEY_RATHAUSMARKT_1, KEY_RATHAUSMARKT_0_PAV_2A, KEY_RATHAUSMARKT_11);
        stub = WfsStubServer.start(responder(
                load(HamburgAddressWfsFixtures.BOROUGHS),
                boroughHits("7"),
                featureCollection(addressMembers),
                hits("2")));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> source().read(batch -> {}));
    }

    @Test
    void given_the_address_wfs_answers_http_500_when_read_then_it_fails_and_hands_over_nothing() {
        stub = WfsStubServer.start(request -> isAddressRequest(request)
                ? StubResponse.status(500, "")
                : responder(List.of()).apply(request));
        List<ImportedAddress> addresses = new ArrayList<>();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source().read(addresses::addAll))
                .withMessageContaining("500");
        assertThat(addresses).isEmpty();
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    // --- constructor ---

    @Test
    void given_a_null_client_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(
                        () -> new HamburgAddressSource(null, parser(), boroughNames(defaultSettings()), BATCH_SIZE));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new HamburgAddressSource(
                        addressClient(defaultSettings()), null, boroughNames(defaultSettings()), BATCH_SIZE));
    }

    @Test
    void given_null_borough_names_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(
                        () -> new HamburgAddressSource(addressClient(defaultSettings()), parser(), null, BATCH_SIZE));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void given_a_batch_size_that_is_not_positive_when_created_then_it_fails(int batchSize) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HamburgAddressSource(
                        addressClient(defaultSettings()), parser(), boroughNames(defaultSettings()), batchSize));
    }

    // --- helpers ---

    /** Serves the recorded boroughs and the given address members, with matching hits. */
    private AddressSource sourceServing(List<String> addressMembers) {
        stub = WfsStubServer.start(responder(addressMembers));
        return source();
    }

    private HamburgAddressSource source() {
        HamburgWfsSettings settings = new HamburgWfsSettings(stub.baseUrl(), Duration.ofSeconds(5), downloadDirectory);
        return new HamburgAddressSource(addressClient(settings), parser(), boroughNames(settings), BATCH_SIZE);
    }

    private static HamburgWfsClient addressClient(HamburgWfsSettings settings) {
        return new HamburgWfsClient(
                settings,
                WfsStubServer.httpClient(),
                HamburgAddressSource.TYPE_NAME,
                HamburgAddressSource.PROPERTY_NAMES);
    }

    private static HamburgBoroughNames boroughNames(HamburgWfsSettings settings) {
        return new HamburgBoroughNames(new HamburgWfsClient(
                settings,
                WfsStubServer.httpClient(),
                HamburgBoroughNames.TYPE_NAME,
                HamburgBoroughNames.PROPERTY_NAMES));
    }

    private static WfsFeatureParser parser() {
        return new WfsFeatureParser(
                HamburgAddressSource.SOURCE_NAMESPACE,
                HamburgAddressSource.ADDRESS_KEY,
                HamburgAddressSource.GEOMETRY,
                HamburgAddressSource.SOURCE_SRID);
    }

    private HamburgWfsSettings defaultSettings() {
        return new HamburgWfsSettings(URI.create("http://127.0.0.1:9/wfs"), Duration.ofSeconds(5), downloadDirectory);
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
                .orElseThrow(() -> new AssertionError("no address with hausschluessel " + key));
    }

    private static List<String> keysOf(List<ImportedAddress> addresses) {
        return addresses.stream()
                .map(imported -> imported.address().sourceKey())
                .toList();
    }

    /** The WFS field an anomaly names: the local name of the element, e.g. {@code hausnummer}. */
    private static String localName(String qualifiedName) {
        return qualifiedName.substring(qualifiedName.indexOf(':') + 1);
    }

    private static List<Path> filesIn(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            return files.toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
