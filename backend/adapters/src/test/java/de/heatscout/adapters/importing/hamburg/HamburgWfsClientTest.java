package de.heatscout.adapters.importing.hamburg;

import static de.heatscout.adapters.importing.hamburg.HamburgWfsFixtures.EXCEPTION_REPORT_UNKNOWN_TYPE;
import static de.heatscout.adapters.importing.hamburg.HamburgWfsFixtures.HITS;
import static de.heatscout.adapters.importing.hamburg.HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE;
import static de.heatscout.adapters.importing.hamburg.HamburgWfsFixtures.UNKNOWN_TYPE_TEXT;
import static de.heatscout.adapters.importing.hamburg.HamburgWfsFixtures.featureCollection;
import static de.heatscout.adapters.importing.hamburg.HamburgWfsFixtures.hits;
import static de.heatscout.adapters.importing.hamburg.HamburgWfsFixtures.hitsWithoutNumberMatched;
import static de.heatscout.adapters.importing.hamburg.HamburgWfsFixtures.load;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.heatscout.adapters.importing.wfs.WfsStubServer;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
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

        client.fetchAll();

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

        client.fetchAll();

        assertThat(stub.requests())
                .allSatisfy(request -> assertThat(request.parameters())
                        .doesNotContainKeys("COUNT", "STARTINDEX", "SORTBY", "OUTPUTFORMAT"));
    }

    @Test
    void given_the_recorded_responses_when_fetching_all_then_the_hits_count_and_the_feature_body_are_returned() {
        String body = load(TARGET_ONE_AREA_PER_VALUE);
        HamburgWfsClient client = clientServing(load(HITS), body);

        var response = client.fetchAll();

        assertThat(response.announcedCount()).isEqualTo(26_160L);
        assertThat(response.body()).isEqualTo(body);
    }

    @Test
    void given_hits_with_zero_features_when_fetching_all_then_the_announced_count_is_zero() {
        String emptyCollection = featureCollection(List.of());
        HamburgWfsClient client = clientServing(hits("0"), emptyCollection);

        var response = client.fetchAll();

        assertThat(response.announcedCount()).isZero();
        assertThat(response.body()).isEqualTo(emptyCollection);
    }

    @ParameterizedTest
    @ValueSource(strings = {"unknown", "", "-1", "26160.0", "many"})
    void given_hits_without_a_non_negative_number_matched_when_fetching_all_then_it_fails(String numberMatched) {
        HamburgWfsClient client = clientServing(hits(numberMatched), load(TARGET_ONE_AREA_PER_VALUE));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(client::fetchAll);
    }

    @Test
    void given_hits_without_number_matched_attribute_when_fetching_all_then_it_fails() {
        HamburgWfsClient client = clientServing(hitsWithoutNumberMatched(), load(TARGET_ONE_AREA_PER_VALUE));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(client::fetchAll);
    }

    @Test
    void given_http_500_on_the_hits_request_when_fetching_all_then_it_fails_with_the_status_code() {
        HamburgWfsClient client = clientFor(request -> isHits(request)
                ? StubResponse.status(500, "Internal Server Error")
                : StubResponse.ok(load(TARGET_ONE_AREA_PER_VALUE)));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(client::fetchAll)
                .withMessageContaining("500");
    }

    @Test
    void given_http_500_on_the_get_feature_request_when_fetching_all_then_it_fails_with_the_status_code() {
        HamburgWfsClient client = clientFor(request ->
                isHits(request) ? StubResponse.ok(load(HITS)) : StubResponse.status(500, "Internal Server Error"));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(client::fetchAll)
                .withMessageContaining("500");
    }

    @Test
    void given_http_400_with_the_recorded_exception_report_when_fetching_all_then_it_fails_with_status_and_text() {
        HamburgWfsClient client = clientFor(request -> StubResponse.status(400, load(EXCEPTION_REPORT_UNKNOWN_TYPE)));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(client::fetchAll)
                .withMessageContaining("400")
                .withMessageContaining(UNKNOWN_TYPE_TEXT);
    }

    @Test
    void given_an_exception_report_with_status_200_for_the_features_when_fetching_all_then_it_fails_with_its_text() {
        HamburgWfsClient client = clientServing(load(HITS), load(EXCEPTION_REPORT_UNKNOWN_TYPE));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(client::fetchAll)
                .withMessageContaining(UNKNOWN_TYPE_TEXT);
    }

    @Test
    void given_a_feature_response_slower_than_the_timeout_when_fetching_all_then_it_fails_with_the_timeout_as_cause() {
        stub = WfsStubServer.start(request -> isHits(request)
                ? StubResponse.ok(load(HITS))
                : StubResponse.ok(load(TARGET_ONE_AREA_PER_VALUE)).delayedBy(Duration.ofSeconds(3)));
        HamburgWfsClient client = new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), Duration.ofMillis(300)), WfsStubServer.httpClient());

        long start = System.nanoTime();
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(client::fetchAll)
                .withCauseInstanceOf(HttpTimeoutException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void given_a_feature_body_that_does_not_complete_within_the_timeout_when_fetching_all_then_it_fails() {
        stub = WfsStubServer.start(request -> isHits(request)
                ? StubResponse.ok(load(HITS))
                : StubResponse.stallingAfterHeaders(Duration.ofSeconds(3)));
        HamburgWfsClient client = new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), Duration.ofMillis(300)), WfsStubServer.httpClient());

        long start = System.nanoTime();
        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(client::fetchAll);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    void given_a_hits_body_that_is_not_xml_when_fetching_all_then_it_fails() {
        HamburgWfsClient client = clientServing(NOT_XML, load(TARGET_ONE_AREA_PER_VALUE));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(client::fetchAll);
    }

    @Test
    void given_a_feature_body_that_is_not_xml_when_fetching_all_then_it_fails() {
        HamburgWfsClient client = clientServing(load(HITS), NOT_XML);

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(client::fetchAll);
    }

    @Test
    void given_a_feature_body_whose_root_is_not_a_feature_collection_when_fetching_all_then_it_fails() {
        HamburgWfsClient client = clientServing(load(HITS), VALUE_COLLECTION);

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(client::fetchAll);
    }

    @Test
    void given_null_settings_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HamburgWfsClient(null, WfsStubServer.httpClient()));
    }

    @Test
    void given_a_null_http_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HamburgWfsClient(HamburgWfsSettings.defaults(), null));
    }

    /** Serves the hits body for {@code RESULTTYPE=hits} and the feature body for any other request. */
    private HamburgWfsClient clientServing(String hitsBody, String featureBody) {
        return clientFor(request -> isHits(request) ? StubResponse.ok(hitsBody) : StubResponse.ok(featureBody));
    }

    private HamburgWfsClient clientFor(Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        return new HamburgWfsClient(new HamburgWfsSettings(stub.baseUrl(), TIMEOUT), WfsStubServer.httpClient());
    }

    private static boolean isHits(StubRequest request) {
        return "hits".equals(request.parameter("RESULTTYPE"));
    }
}
