package de.myheatplan.adapters.importing.wfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WfsHttpClientTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final URI BASE_URL = URI.create("https://geodienste.hamburg.de/wfs_zielszenario_kwp");

    private WfsStubServer stub;

    @TempDir
    private Path downloadDirectory;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    @Test
    void given_http_200_when_getting_then_the_complete_body_is_returned_as_utf8() {
        String body = HamburgWfsFixtures.load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE);
        WfsHttpClient client = clientFor(request -> StubResponse.ok(body), TIMEOUT);

        String received = client.get(stubUri(Map.of("REQUEST", "GetFeature")));

        assertThat(received).isEqualTo(body).contains("Für dezentral und Wärmenetz gleichwertig geeignet");
    }

    @Test
    void given_a_uri_when_getting_then_one_get_request_with_its_path_and_parameters_is_sent() {
        WfsHttpClient client = clientFor(request -> StubResponse.ok("<ok/>"), TIMEOUT);
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("SERVICE", "WFS");
        parameters.put("TYPENAMES", "de.hh.up:zielszenario");

        client.get(stubUri(parameters));

        assertThat(stub.requests()).singleElement().satisfies(request -> {
            assertThat(request.method()).isEqualTo("GET");
            assertThat(request.path()).isEqualTo(WfsStubServer.PATH);
            assertThat(request.parameters()).containsExactlyEntriesOf(parameters);
        });
    }

    @Test
    void given_http_500_when_getting_then_it_fails_with_the_status_code() {
        WfsHttpClient client = clientFor(request -> StubResponse.status(500, "Internal Server Error"), TIMEOUT);

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.get(stubUri(Map.of())))
                .withMessageContaining("500");
    }

    @Test
    void given_http_400_with_an_exception_report_when_getting_then_it_fails_with_status_and_exception_text() {
        String report = HamburgWfsFixtures.load(HamburgWfsFixtures.EXCEPTION_REPORT_UNKNOWN_TYPE);
        WfsHttpClient client = clientFor(request -> StubResponse.status(400, report), TIMEOUT);

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.get(stubUri(Map.of("TYPENAMES", "de.hh.up:does_not_exist"))))
                .withMessageContaining("400")
                .withMessageContaining(HamburgWfsFixtures.UNKNOWN_TYPE_TEXT);
    }

    @Test
    void given_response_headers_slower_than_the_timeout_when_getting_then_it_fails_with_the_timeout_as_cause() {
        WfsHttpClient client = clientFor(
                request -> StubResponse.ok("<late/>").delayedBy(Duration.ofSeconds(3)), Duration.ofMillis(200));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.get(stubUri(Map.of())))
                .withCauseInstanceOf(HttpTimeoutException.class);
    }

    @Test
    void given_a_body_that_does_not_complete_within_the_timeout_when_getting_then_it_fails_within_the_timeout() {
        WfsHttpClient client =
                clientFor(request -> StubResponse.stallingAfterHeaders(Duration.ofSeconds(3)), Duration.ofMillis(300));

        long start = System.nanoTime();
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.get(stubUri(Map.of())))
                .withCauseInstanceOf(HttpTimeoutException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void given_an_unreachable_service_when_getting_then_it_fails_with_the_io_error_as_cause() {
        WfsStubServer stopped = WfsStubServer.start(request -> StubResponse.ok(""));
        URI unreachable = stopped.baseUrl();
        stopped.close();
        WfsHttpClient client = new WfsHttpClient(WfsStubServer.httpClient(), TIMEOUT);

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.get(unreachable))
                .withCauseInstanceOf(IOException.class);
    }

    @Test
    void given_the_thread_is_interrupted_when_getting_then_it_fails_and_keeps_the_interrupt_flag() {
        WfsHttpClient client =
                clientFor(request -> StubResponse.ok("<late/>").delayedBy(Duration.ofSeconds(2)), TIMEOUT);

        Thread.currentThread().interrupt();
        try {
            assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> client.get(stubUri(Map.of())));
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void given_http_200_when_downloading_then_the_file_contains_exactly_the_body_bytes_in_utf8() throws IOException {
        String body = HamburgWfsFixtures.load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE);
        WfsHttpClient client = clientFor(request -> StubResponse.ok(body), TIMEOUT);
        Path file = downloadDirectory.resolve("response.xml");

        client.download(stubUri(Map.of("REQUEST", "GetFeature")), file);

        assertThat(Files.readAllBytes(file)).isEqualTo(body.getBytes(StandardCharsets.UTF_8));
        assertThat(Files.readString(file, StandardCharsets.UTF_8))
                .contains("Für dezentral und Wärmenetz gleichwertig geeignet");
    }

    @Test
    void given_http_500_when_downloading_then_it_fails_with_the_status_code() {
        WfsHttpClient client = clientFor(request -> StubResponse.status(500, "Internal Server Error"), TIMEOUT);

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.download(stubUri(Map.of()), downloadDirectory.resolve("response.xml")))
                .withMessageContaining("500");
    }

    @Test
    void given_http_400_with_an_exception_report_when_downloading_then_it_fails_with_status_and_exception_text() {
        String report = HamburgWfsFixtures.load(HamburgWfsFixtures.EXCEPTION_REPORT_UNKNOWN_TYPE);
        WfsHttpClient client = clientFor(request -> StubResponse.status(400, report), TIMEOUT);
        URI uri = stubUri(Map.of("TYPENAMES", "de.hh.up:does_not_exist"));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.download(uri, downloadDirectory.resolve("response.xml")))
                .withMessageContaining("400")
                .withMessageContaining(HamburgWfsFixtures.UNKNOWN_TYPE_TEXT);
    }

    @Test
    void given_response_headers_slower_than_the_timeout_when_downloading_then_it_fails_with_the_timeout_as_cause() {
        WfsHttpClient client = clientFor(
                request -> StubResponse.ok("<late/>").delayedBy(Duration.ofSeconds(3)), Duration.ofMillis(200));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.download(stubUri(Map.of()), downloadDirectory.resolve("response.xml")))
                .withCauseInstanceOf(HttpTimeoutException.class);
    }

    @Test
    void given_a_body_that_does_not_complete_within_the_timeout_when_downloading_then_it_fails_within_the_timeout() {
        WfsHttpClient client =
                clientFor(request -> StubResponse.stallingAfterHeaders(Duration.ofSeconds(3)), Duration.ofMillis(300));

        long start = System.nanoTime();
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.download(stubUri(Map.of()), downloadDirectory.resolve("response.xml")))
                .withCauseInstanceOf(HttpTimeoutException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void given_a_null_http_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new WfsHttpClient(null, TIMEOUT));
    }

    @Test
    void given_a_null_timeout_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new WfsHttpClient(WfsStubServer.httpClient(), null));
    }

    @Test
    void given_parameters_when_building_the_uri_then_base_url_is_kept_and_the_parameters_follow_in_their_order() {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("SERVICE", "WFS");
        parameters.put("VERSION", "2.0.0");
        parameters.put("REQUEST", "GetFeature");
        parameters.put("TYPENAMES", "de.hh.up:zielszenario");
        parameters.put("RESULTTYPE", "hits");

        URI uri = WfsHttpClient.uri(BASE_URL, parameters);

        assertThat(uri.getScheme()).isEqualTo("https");
        assertThat(uri.getHost()).isEqualTo("geodienste.hamburg.de");
        assertThat(uri.getPath()).isEqualTo("/wfs_zielszenario_kwp");
        assertThat(namesIn(uri)).containsExactly("SERVICE", "VERSION", "REQUEST", "TYPENAMES", "RESULTTYPE");
        assertThat(decodedQueryOf(uri)).containsExactlyEntriesOf(parameters);
    }

    @Test
    void given_values_with_plus_semicolon_space_colon_and_comma_when_building_the_uri_then_they_are_url_encoded() {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("OUTPUTFORMAT", "application/gml+xml; version=3.2");
        parameters.put("TYPENAMES", "de.hh.up:zielszenario");
        parameters.put("SORTBY", "schl5 ASC");
        parameters.put("PROPERTYNAME", "schl5,wvg_2045");

        URI uri = WfsHttpClient.uri(BASE_URL, parameters);

        assertThat(uri.getRawQuery())
                .contains("%2B")
                .contains("%3B")
                .doesNotContain(" ")
                .doesNotContain("+xml");
        assertThat(decodedQueryOf(uri)).containsExactlyEntriesOf(parameters);
    }

    @Test
    void given_a_parameter_name_with_reserved_characters_when_building_the_uri_then_the_name_is_url_encoded_too() {
        URI uri = WfsHttpClient.uri(BASE_URL, Map.of("A&B=C", "x"));

        assertThat(namesIn(uri)).containsExactly("A&B=C");
        assertThat(decodedQueryOf(uri)).containsExactlyEntriesOf(Map.of("A&B=C", "x"));
    }

    @Test
    void given_a_built_uri_when_getting_it_from_the_stub_then_the_stub_receives_the_original_values() {
        WfsHttpClient client = clientFor(request -> StubResponse.ok("<ok/>"), TIMEOUT);
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("OUTPUTFORMAT", "application/gml+xml; version=3.2");
        parameters.put("TYPENAMES", "de.hh.up:zielszenario");

        client.get(WfsHttpClient.uri(stub.baseUrl(), parameters));

        assertThat(stub.requests())
                .singleElement()
                .extracting(StubRequest::parameters)
                .isEqualTo(parameters);
    }

    private WfsHttpClient clientFor(Function<StubRequest, StubResponse> responder, Duration timeout) {
        stub = WfsStubServer.start(responder);
        return new WfsHttpClient(WfsStubServer.httpClient(), timeout);
    }

    private URI stubUri(Map<String, String> parameters) {
        return WfsHttpClient.uri(stub.baseUrl(), parameters);
    }

    private static List<String> namesIn(URI uri) {
        return Arrays.stream(uri.getRawQuery().split("&"))
                .map(pair -> decode(pair.substring(0, pair.indexOf('='))))
                .toList();
    }

    private static Map<String, String> decodedQueryOf(URI uri) {
        Map<String, String> parameters = new LinkedHashMap<>();
        for (String pair : uri.getRawQuery().split("&")) {
            int separator = pair.indexOf('=');
            parameters.put(decode(pair.substring(0, separator)), decode(pair.substring(separator + 1)));
        }
        return parameters;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
