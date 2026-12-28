package de.myheatplan.adapters.importing.hamburg;

import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.EXCEPTION_REPORT_UNKNOWN_TYPE;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.HITS;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.UNKNOWN_TYPE_TEXT;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.featureCollection;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.hits;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.hitsWithoutNumberMatched;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.load;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.adapters.importing.wfs.WfsStubServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HamburgWfsClientTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final Map<String, String> GET_FEATURE_PARAMETERS = Map.of(
            "SERVICE", "WFS",
            "VERSION", "2.0.0",
            "REQUEST", "GetFeature",
            "TYPENAMES", "de.hh.up:zielszenario");
    private static final String NOT_XML = "Service temporarily unavailable";
    private static final String VALUE_COLLECTION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<wfs:ValueCollection xmlns:wfs=\"http://www.opengis.net/wfs/2.0\""
            + " numberMatched=\"0\" numberReturned=\"0\"/>";
    private static final String TEMP_FILE_PREFIX = "myheatplan-wfs-";
    private static final String ADDRESS_TYPE_NAME = "dog:Hauskoordinaten";
    private static final List<String> ADDRESS_PROPERTY_NAMES =
            List.of("iso19112:position", "dog:hausschluessel", "dog:strassenname");

    @TempDir
    private Path downloadDirectory;

    private WfsStubServer stub;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    @Test
    void given_the_service_when_fetching_all_then_a_hits_request_is_sent_first_and_then_one_get_feature_request() {
        HamburgWfsClient client = clientServing(load(HITS), load(TARGET_ONE_AREA_PER_VALUE));

        client.fetchAll(HamburgWfsClientTest::drain);

        assertThat(stub.requests()).hasSize(2);
        StubRequest hitsRequest = stub.requests().get(0);
        StubRequest featureRequest = stub.requests().get(1);
        assertThat(hitsRequest.method()).isEqualTo("GET");
        assertThat(hitsRequest.path()).isEqualTo(WfsStubServer.PATH);
        Map<String, String> hitsParameters = new HashMap<>(GET_FEATURE_PARAMETERS);
        hitsParameters.put("RESULTTYPE", "hits");
        assertThat(hitsRequest.parameters()).containsExactlyInAnyOrderEntriesOf(hitsParameters);
        assertThat(featureRequest.method()).isEqualTo("GET");
        assertThat(featureRequest.path()).isEqualTo(WfsStubServer.PATH);
        assertThat(featureRequest.parameters()).containsExactlyInAnyOrderEntriesOf(GET_FEATURE_PARAMETERS);
    }

    @Test
    void given_the_service_when_fetching_all_then_no_paging_sorting_or_output_format_parameter_is_sent() {
        HamburgWfsClient client = clientServing(load(HITS), load(TARGET_ONE_AREA_PER_VALUE));

        client.fetchAll(HamburgWfsClientTest::drain);

        assertThat(stub.requests())
                .allSatisfy(request -> assertThat(request.parameters())
                        .doesNotContainKeys("COUNT", "STARTINDEX", "SORTBY", "OUTPUTFORMAT"));
    }

    @Test
    void given_the_recorded_responses_when_fetching_all_then_the_hits_count_is_returned() {
        HamburgWfsClient client = clientServing(load(HITS), load(TARGET_ONE_AREA_PER_VALUE));

        long announcedCount = client.fetchAll(HamburgWfsClientTest::drain);

        assertThat(announcedCount).isEqualTo(26_160L);
    }

    @Test
    void given_the_recorded_responses_when_fetching_all_then_the_reader_receives_exactly_the_get_feature_body() {
        String body = load(TARGET_ONE_AREA_PER_VALUE);
        HamburgWfsClient client = clientServing(load(HITS), body);
        AtomicReference<byte[]> received = new AtomicReference<>();

        client.fetchAll(in -> received.set(readAll(in)));

        assertThat(received.get()).isEqualTo(body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void
            given_hits_with_zero_features_when_fetching_all_then_the_count_is_zero_and_the_reader_gets_the_empty_collection() {
        String emptyCollection = featureCollection(List.of());
        HamburgWfsClient client = clientServing(hits("0"), emptyCollection);
        AtomicReference<byte[]> received = new AtomicReference<>();

        long announcedCount = client.fetchAll(in -> received.set(readAll(in)));

        assertThat(announcedCount).isZero();
        assertThat(received.get()).isEqualTo(emptyCollection.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void given_the_service_when_the_reader_runs_then_the_response_is_a_temp_file_in_the_configured_directory() {
        HamburgWfsClient client = clientServing(load(HITS), load(TARGET_ONE_AREA_PER_VALUE));
        List<Path> filesDuringRead = new ArrayList<>();

        client.fetchAll(in -> {
            drain(in);
            filesDuringRead.addAll(filesIn(downloadDirectory));
        });

        assertThat(filesDuringRead)
                .singleElement()
                .satisfies(file -> assertThat(file.getFileName().toString()).startsWith(TEMP_FILE_PREFIX));
    }

    @Test
    void given_a_successful_fetch_when_it_returns_then_the_temp_file_is_deleted() {
        HamburgWfsClient client = clientServing(load(HITS), load(TARGET_ONE_AREA_PER_VALUE));

        client.fetchAll(HamburgWfsClientTest::drain);

        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_reader_that_throws_when_fetching_all_then_its_exception_propagates_and_the_temp_file_is_deleted() {
        HamburgWfsClient client = clientServing(load(HITS), load(TARGET_ONE_AREA_PER_VALUE));
        IllegalStateException failure = new IllegalStateException("reader failed");

        assertThatThrownBy(() -> client.fetchAll(in -> {
                    throw failure;
                }))
                .isSameAs(failure);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"unknown", "", "-1", "26160.0", "many"})
    void given_hits_without_a_non_negative_number_matched_when_fetching_all_then_it_fails(String numberMatched) {
        HamburgWfsClient client = clientServing(hits(numberMatched), load(TARGET_ONE_AREA_PER_VALUE));
        RecordingReader reader = new RecordingReader();

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> client.fetchAll(reader));
        assertThat(reader.called).isFalse();
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_hits_without_number_matched_attribute_when_fetching_all_then_it_fails() {
        HamburgWfsClient client = clientServing(hitsWithoutNumberMatched(), load(TARGET_ONE_AREA_PER_VALUE));
        RecordingReader reader = new RecordingReader();

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> client.fetchAll(reader));
        assertThat(reader.called).isFalse();
    }

    @Test
    void given_http_500_on_the_hits_request_when_fetching_all_then_it_fails_with_the_status_code() {
        HamburgWfsClient client = clientFor(request -> isHits(request)
                ? StubResponse.status(500, "Internal Server Error")
                : StubResponse.ok(load(TARGET_ONE_AREA_PER_VALUE)));
        RecordingReader reader = new RecordingReader();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(reader))
                .withMessageContaining("500");
        assertThat(reader.called).isFalse();
    }

    @Test
    void given_http_500_on_the_get_feature_request_when_fetching_all_then_it_fails_and_the_temp_file_is_deleted() {
        HamburgWfsClient client = clientFor(request ->
                isHits(request) ? StubResponse.ok(load(HITS)) : StubResponse.status(500, "Internal Server Error"));
        RecordingReader reader = new RecordingReader();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(reader))
                .withMessageContaining("500");
        assertThat(reader.called).isFalse();
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_http_400_with_the_recorded_exception_report_when_fetching_all_then_it_fails_with_status_and_text() {
        HamburgWfsClient client = clientFor(request -> StubResponse.status(400, load(EXCEPTION_REPORT_UNKNOWN_TYPE)));
        RecordingReader reader = new RecordingReader();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(reader))
                .withMessageContaining("400")
                .withMessageContaining(UNKNOWN_TYPE_TEXT);
        assertThat(reader.called).isFalse();
    }

    @Test
    void given_http_400_with_the_exception_report_for_the_features_when_fetching_all_then_the_temp_file_is_deleted() {
        HamburgWfsClient client = clientFor(request -> isHits(request)
                ? StubResponse.ok(load(HITS))
                : StubResponse.status(400, load(EXCEPTION_REPORT_UNKNOWN_TYPE)));
        RecordingReader reader = new RecordingReader();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(reader))
                .withMessageContaining("400")
                .withMessageContaining(UNKNOWN_TYPE_TEXT);
        assertThat(reader.called).isFalse();
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_an_exception_report_with_status_200_for_the_features_when_fetching_all_then_it_fails_with_its_text() {
        HamburgWfsClient client = clientServing(load(HITS), load(EXCEPTION_REPORT_UNKNOWN_TYPE));
        RecordingReader reader = new RecordingReader();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(reader))
                .withMessageContaining(UNKNOWN_TYPE_TEXT);
        assertThat(reader.called).isFalse();
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_feature_response_slower_than_the_timeout_when_fetching_all_then_it_fails_with_the_timeout_as_cause() {
        HamburgWfsClient client = clientWithTimeout(
                request -> isHits(request)
                        ? StubResponse.ok(load(HITS))
                        : StubResponse.ok(load(TARGET_ONE_AREA_PER_VALUE)).delayedBy(Duration.ofSeconds(3)),
                Duration.ofMillis(300));
        RecordingReader reader = new RecordingReader();

        long start = System.nanoTime();
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(reader))
                .withCauseInstanceOf(HttpTimeoutException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        assertThat(reader.called).isFalse();
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_feature_body_that_does_not_complete_within_the_timeout_when_fetching_all_then_it_fails() {
        HamburgWfsClient client = clientWithTimeout(
                request -> isHits(request)
                        ? StubResponse.ok(load(HITS))
                        : StubResponse.stallingAfterHeaders(Duration.ofSeconds(3)),
                Duration.ofMillis(300));
        RecordingReader reader = new RecordingReader();

        long start = System.nanoTime();
        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> client.fetchAll(reader));
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        assertThat(reader.called).isFalse();
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_hits_body_that_is_not_xml_when_fetching_all_then_it_fails() {
        HamburgWfsClient client = clientServing(NOT_XML, load(TARGET_ONE_AREA_PER_VALUE));
        RecordingReader reader = new RecordingReader();

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> client.fetchAll(reader));
        assertThat(reader.called).isFalse();
    }

    @Test
    void given_a_feature_body_that_is_not_xml_when_fetching_all_then_it_fails_and_the_temp_file_is_deleted() {
        HamburgWfsClient client = clientServing(load(HITS), NOT_XML);
        RecordingReader reader = new RecordingReader();

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> client.fetchAll(reader));
        assertThat(reader.called).isFalse();
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_feature_body_whose_root_is_not_a_feature_collection_when_fetching_all_then_it_fails() {
        HamburgWfsClient client = clientServing(load(HITS), VALUE_COLLECTION);
        RecordingReader reader = new RecordingReader();

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> client.fetchAll(reader));
        assertThat(reader.called).isFalse();
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_null_settings_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HamburgWfsClient(null, WfsStubServer.httpClient()));
    }

    @Test
    void given_a_null_http_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HamburgWfsClient(HamburgWfsSettings.defaults(), null));
    }

    // --- #70: constructor with type name and property names (DS-HH-05) ---

    @Test
    void given_a_type_name_and_property_names_when_fetching_all_then_both_requests_send_them_comma_joined() {
        HamburgWfsClient client = clientFor(
                ADDRESS_TYPE_NAME,
                ADDRESS_PROPERTY_NAMES,
                request -> isHits(request)
                        ? StubResponse.ok(load(HITS))
                        : StubResponse.ok(load(TARGET_ONE_AREA_PER_VALUE)));

        client.fetchAll(HamburgWfsClientTest::drain);

        assertThat(stub.requests()).hasSize(2);
        Map<String, String> featureParameters = Map.of(
                "SERVICE", "WFS",
                "VERSION", "2.0.0",
                "REQUEST", "GetFeature",
                "TYPENAMES", ADDRESS_TYPE_NAME,
                "PROPERTYNAME", String.join(",", ADDRESS_PROPERTY_NAMES));
        Map<String, String> hitsParameters = new HashMap<>(featureParameters);
        hitsParameters.put("RESULTTYPE", "hits");
        assertThat(stub.requests().get(0).parameters()).containsExactlyInAnyOrderEntriesOf(hitsParameters);
        assertThat(stub.requests().get(1).parameters()).containsExactlyInAnyOrderEntriesOf(featureParameters);
    }

    @Test
    void given_an_empty_property_name_list_when_fetching_all_then_no_propertyname_parameter_is_sent() {
        HamburgWfsClient client = clientFor(
                ADDRESS_TYPE_NAME,
                List.of(),
                request -> isHits(request)
                        ? StubResponse.ok(load(HITS))
                        : StubResponse.ok(load(TARGET_ONE_AREA_PER_VALUE)));

        client.fetchAll(HamburgWfsClientTest::drain);

        assertThat(stub.requests()).hasSize(2).allSatisfy(request -> {
            assertThat(request.parameters()).doesNotContainKey("PROPERTYNAME");
            assertThat(request.parameter("TYPENAMES")).isEqualTo(ADDRESS_TYPE_NAME);
        });
    }

    @Test
    void given_a_type_name_and_property_names_when_fetching_all_then_no_paging_sorting_or_output_format_is_sent() {
        HamburgWfsClient client = clientFor(
                ADDRESS_TYPE_NAME,
                ADDRESS_PROPERTY_NAMES,
                request -> isHits(request)
                        ? StubResponse.ok(load(HITS))
                        : StubResponse.ok(load(TARGET_ONE_AREA_PER_VALUE)));

        client.fetchAll(HamburgWfsClientTest::drain);

        assertThat(stub.requests())
                .allSatisfy(request -> assertThat(request.parameters())
                        .doesNotContainKeys("COUNT", "STARTINDEX", "SORTBY", "OUTPUTFORMAT"));
    }

    @Test
    void given_a_type_name_and_property_names_when_fetching_all_then_the_count_is_returned_and_the_temp_file_deleted() {
        String body = load(TARGET_ONE_AREA_PER_VALUE);
        HamburgWfsClient client = clientFor(
                ADDRESS_TYPE_NAME,
                ADDRESS_PROPERTY_NAMES,
                request -> isHits(request) ? StubResponse.ok(hits("302573")) : StubResponse.ok(body));
        AtomicReference<byte[]> received = new AtomicReference<>();

        long announcedCount = client.fetchAll(in -> received.set(readAll(in)));

        assertThat(announcedCount).isEqualTo(302_573L);
        assertThat(received.get()).isEqualTo(body.getBytes(StandardCharsets.UTF_8));
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_type_name_and_property_names_and_a_failing_reader_when_fetching_all_then_the_temp_file_is_deleted() {
        HamburgWfsClient client = clientFor(
                ADDRESS_TYPE_NAME,
                ADDRESS_PROPERTY_NAMES,
                request -> isHits(request)
                        ? StubResponse.ok(load(HITS))
                        : StubResponse.ok(load(TARGET_ONE_AREA_PER_VALUE)));
        IllegalStateException failure = new IllegalStateException("reader failed");

        assertThatThrownBy(() -> client.fetchAll(in -> {
                    throw failure;
                }))
                .isSameAs(failure);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_null_type_name_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new HamburgWfsClient(
                        HamburgWfsSettings.defaults(), WfsStubServer.httpClient(), null, ADDRESS_PROPERTY_NAMES));
    }

    @Test
    void given_null_property_names_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new HamburgWfsClient(
                        HamburgWfsSettings.defaults(), WfsStubServer.httpClient(), ADDRESS_TYPE_NAME, null));
    }

    private HamburgWfsClient clientFor(
            String typeName, List<String> propertyNames, Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        return new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), TIMEOUT, downloadDirectory),
                WfsStubServer.httpClient(),
                typeName,
                propertyNames);
    }

    /** Serves the hits body for {@code RESULTTYPE=hits} and the feature body for any other request. */
    private HamburgWfsClient clientServing(String hitsBody, String featureBody) {
        return clientFor(request -> isHits(request) ? StubResponse.ok(hitsBody) : StubResponse.ok(featureBody));
    }

    private HamburgWfsClient clientFor(Function<StubRequest, StubResponse> responder) {
        return clientWithTimeout(responder, TIMEOUT);
    }

    private HamburgWfsClient clientWithTimeout(Function<StubRequest, StubResponse> responder, Duration timeout) {
        stub = WfsStubServer.start(responder);
        return new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), timeout, downloadDirectory), WfsStubServer.httpClient());
    }

    private static boolean isHits(StubRequest request) {
        return "hits".equals(request.parameter("RESULTTYPE"));
    }

    private static void drain(InputStream in) {
        readAll(in);
    }

    private static byte[] readAll(InputStream in) {
        try {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<Path> filesIn(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            return files.toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Feature reader that only records whether it was called. */
    private static final class RecordingReader implements Consumer<InputStream> {

        private boolean called;

        @Override
        public void accept(InputStream in) {
            called = true;
        }
    }
}
