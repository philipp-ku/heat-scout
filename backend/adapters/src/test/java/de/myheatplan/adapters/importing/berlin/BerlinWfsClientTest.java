package de.myheatplan.adapters.importing.berlin;

import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AA_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.EXCEPTION_REPORT_UNKNOWN_TYPE;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_EXISTING_NETWORK;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_NO_VALUES;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_PLANNED_EXTENSION;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.load;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.member;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.page;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import com.sun.net.httpserver.HttpServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class BerlinWfsClientTest {

    private static final String TYPE_NAME = "waermeplanung:aa_waermeversorgungsgeb_2045";
    private static final List<String> PROPERTY_NAMES = List.of("schl5", "wvg_2045_diff");
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final String TEMPLATE = load(AA_THREE_AREAS);
    private static final String MEMBER_1 = member(TEMPLATE, KEY_EXISTING_NETWORK);
    private static final String MEMBER_2 = member(TEMPLATE, KEY_NO_VALUES);
    private static final String MEMBER_3 = member(TEMPLATE, KEY_PLANNED_EXTENSION);

    private WfsStubServer stub;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    @Test
    void given_three_features_and_page_size_two_when_fetching_all_then_both_pages_are_returned_in_order() {
        String firstPage = page(TEMPLATE, "3", List.of(MEMBER_1, MEMBER_2));
        String secondPage = page(TEMPLATE, "3", List.of(MEMBER_3));
        BerlinWfsClient client = clientFor(2, byStartIndex(Map.of(0, firstPage, 2, secondPage)));

        List<String> pages = client.fetchAll(TYPE_NAME, PROPERTY_NAMES);

        assertThat(pages).containsExactly(firstPage, secondPage);
        assertThat(stub.requests()).extracting(StubRequest::startIndex).containsExactly(0, 2);
    }

    @Test
    void given_two_pages_when_fetching_all_then_every_request_carries_all_wfs_query_parameters() {
        BerlinWfsClient client = clientFor(
                2,
                byStartIndex(Map.of(
                        0, page(TEMPLATE, "3", List.of(MEMBER_1, MEMBER_2)),
                        2, page(TEMPLATE, "3", List.of(MEMBER_3)))));

        client.fetchAll(TYPE_NAME, PROPERTY_NAMES);

        assertThat(stub.requests()).hasSize(2);
        for (int i = 0; i < 2; i++) {
            StubRequest request = stub.requests().get(i);
            assertThat(request.method()).isEqualTo("GET");
            assertThat(request.path()).isEqualTo(WfsStubServer.PATH);
            assertThat(request.parameters())
                    .containsOnly(
                            Map.entry("SERVICE", "WFS"),
                            Map.entry("VERSION", "2.0.0"),
                            Map.entry("REQUEST", "GetFeature"),
                            Map.entry("TYPENAMES", TYPE_NAME),
                            Map.entry("PROPERTYNAME", "schl5,wvg_2045_diff"),
                            Map.entry("SORTBY", "schl5 ASC"),
                            Map.entry("COUNT", "2"),
                            Map.entry("STARTINDEX", String.valueOf(i * 2)));
        }
    }

    @Test
    void given_no_property_names_when_fetching_all_then_the_propertyname_parameter_is_omitted() {
        BerlinWfsClient client =
                clientFor(5, byStartIndex(Map.of(0, page(TEMPLATE, "3", List.of(MEMBER_1, MEMBER_2, MEMBER_3)))));

        client.fetchAll(TYPE_NAME, List.of());

        assertThat(stub.requests()).singleElement().satisfies(request -> {
            assertThat(request.parameters()).doesNotContainKey("PROPERTYNAME");
            assertThat(request.parameters()).containsEntry("TYPENAMES", TYPE_NAME);
        });
    }

    @Test
    void
            given_unknown_number_matched_and_a_full_page_followed_by_an_empty_page_when_fetching_all_then_only_the_full_page_is_returned() {
        String fullPage = page(TEMPLATE, "unknown", List.of(MEMBER_1, MEMBER_2, MEMBER_3));
        String emptyPage = page(TEMPLATE, "unknown", List.of());
        BerlinWfsClient client = clientFor(3, byStartIndex(Map.of(0, fullPage, 3, emptyPage)));

        List<String> pages = client.fetchAll(TYPE_NAME, PROPERTY_NAMES);

        assertThat(pages).containsExactly(fullPage);
        assertThat(stub.requests()).extracting(StubRequest::startIndex).containsExactly(0, 3);
    }

    @Test
    void given_number_matched_equal_to_the_page_size_when_fetching_all_then_exactly_one_request_is_sent() {
        String onlyPage = page(TEMPLATE, "3", List.of(MEMBER_1, MEMBER_2, MEMBER_3));
        BerlinWfsClient client = clientFor(3, byStartIndex(Map.of(0, onlyPage)));

        List<String> pages = client.fetchAll(TYPE_NAME, PROPERTY_NAMES);

        assertThat(pages).containsExactly(onlyPage);
        assertThat(stub.requests()).hasSize(1);
    }

    @Test
    void given_http_400_with_an_exception_report_when_fetching_all_then_it_fails_with_status_and_exception_text() {
        BerlinWfsClient client = clientFor(5, request -> StubResponse.status(400, load(EXCEPTION_REPORT_UNKNOWN_TYPE)));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll("waermeplanung:does_not_exist", PROPERTY_NAMES))
                .withMessageContaining("400")
                .withMessageContaining("Feature type waermeplanung:does_not_exist unknown");
    }

    @Test
    void given_http_500_when_fetching_all_then_it_fails_with_the_status_code() {
        BerlinWfsClient client = clientFor(5, request -> StubResponse.status(500, "Internal Server Error"));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(TYPE_NAME, PROPERTY_NAMES))
                .withMessageContaining("500");
    }

    @Test
    void given_an_exception_report_with_status_200_when_fetching_all_then_it_fails_with_the_exception_text() {
        BerlinWfsClient client = clientFor(5, request -> StubResponse.ok(load(EXCEPTION_REPORT_UNKNOWN_TYPE)));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(TYPE_NAME, PROPERTY_NAMES))
                .withMessageContaining("Feature type waermeplanung:does_not_exist unknown");
    }

    @Test
    void given_a_service_slower_than_the_timeout_when_fetching_all_then_it_fails_with_the_timeout_as_cause() {
        stub = WfsStubServer.start(request ->
                StubResponse.ok(page(TEMPLATE, "1", List.of(MEMBER_1))).delayedBy(Duration.ofSeconds(3)));
        BerlinWfsClient client = new BerlinWfsClient(
                new BerlinWfsSettings(stub.baseUrl(), 5, Duration.ofMillis(200)), WfsStubServer.httpClient());

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(TYPE_NAME, PROPERTY_NAMES))
                .withCauseInstanceOf(HttpTimeoutException.class);
    }

    @Test
    void given_a_service_that_stalls_after_the_headers_when_fetching_all_then_it_fails_within_the_timeout()
            throws IOException {
        HttpServer stalling = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        stalling.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().flush();
            sleepQuietly(Duration.ofSeconds(3));
            exchange.close();
        });
        stalling.setExecutor(Executors.newCachedThreadPool());
        stalling.start();
        try {
            URI baseUrl = URI.create("http://127.0.0.1:" + stalling.getAddress().getPort() + "/wfs");
            BerlinWfsClient client = new BerlinWfsClient(
                    new BerlinWfsSettings(baseUrl, 5, Duration.ofMillis(300)), WfsStubServer.httpClient());

            long start = System.nanoTime();
            assertThatExceptionOfType(HeatSupplySourceException.class)
                    .isThrownBy(() -> client.fetchAll(TYPE_NAME, PROPERTY_NAMES));
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        } finally {
            stalling.stop(0);
        }
    }

    private static void sleepQuietly(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void given_an_unreachable_service_when_fetching_all_then_it_fails_with_the_io_error_as_cause() {
        WfsStubServer stopped = WfsStubServer.start(request -> StubResponse.ok(""));
        URI unreachable = stopped.baseUrl();
        stopped.close();
        BerlinWfsClient client =
                new BerlinWfsClient(new BerlinWfsSettings(unreachable, 5, TIMEOUT), WfsStubServer.httpClient());

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(TYPE_NAME, PROPERTY_NAMES))
                .withCauseInstanceOf(IOException.class);
    }

    @Test
    void given_number_matched_changes_between_pages_when_fetching_all_then_it_fails() {
        BerlinWfsClient client = clientFor(
                2,
                byStartIndex(Map.of(
                        0, page(TEMPLATE, "3", List.of(MEMBER_1, MEMBER_2)),
                        2, page(TEMPLATE, "4", List.of(MEMBER_3)))));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(TYPE_NAME, PROPERTY_NAMES));
    }

    @Test
    void given_five_features_announced_but_the_second_page_is_empty_when_fetching_all_then_it_fails() {
        BerlinWfsClient client = clientFor(
                2,
                byStartIndex(Map.of(
                        0, page(TEMPLATE, "5", List.of(MEMBER_1, MEMBER_2)),
                        2, page(TEMPLATE, "5", List.of()))));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(TYPE_NAME, PROPERTY_NAMES));
    }

    @Test
    void given_a_body_that_is_not_xml_when_fetching_all_then_it_fails() {
        BerlinWfsClient client = clientFor(5, request -> StubResponse.ok("Service temporarily unavailable"));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(TYPE_NAME, PROPERTY_NAMES));
    }

    @Test
    void given_well_formed_xml_whose_root_is_not_a_feature_collection_when_fetching_all_then_it_fails() {
        BerlinWfsClient client = clientFor(
                5,
                request -> StubResponse.ok("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                        + "<wfs:ValueCollection xmlns:wfs=\"http://www.opengis.net/wfs/2.0\""
                        + " numberMatched=\"0\" numberReturned=\"0\"/>"));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> client.fetchAll(TYPE_NAME, PROPERTY_NAMES));
    }

    @Test
    void given_the_thread_is_interrupted_when_fetching_all_then_it_fails_and_keeps_the_interrupt_flag() {
        BerlinWfsClient client = clientFor(
                5,
                request ->
                        StubResponse.ok(page(TEMPLATE, "1", List.of(MEMBER_1))).delayedBy(Duration.ofSeconds(2)));

        Thread.currentThread().interrupt();
        try {
            assertThatExceptionOfType(HeatSupplySourceException.class)
                    .isThrownBy(() -> client.fetchAll(TYPE_NAME, PROPERTY_NAMES));
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    // --- #69: paging sorted by another attribute and handed over page by page ---

    @Test
    void given_the_sort_attribute_adr_ident_when_fetching_then_every_request_is_sorted_by_it() {
        stub = WfsStubServer.start(byStartIndex(Map.of(
                0, page(TEMPLATE, "3", List.of(MEMBER_1, MEMBER_2)),
                2, page(TEMPLATE, "3", List.of(MEMBER_3)))));
        BerlinWfsClient client = new BerlinWfsClient(
                new BerlinWfsSettings(stub.baseUrl(), 2, TIMEOUT), WfsStubServer.httpClient(), "adr_ident");

        client.fetchAll(TYPE_NAME, PROPERTY_NAMES);

        assertThat(stub.requests())
                .hasSize(2)
                .allSatisfy(request -> assertThat(request.parameter("SORTBY")).isEqualTo("adr_ident ASC"));
    }

    @Test
    void given_two_pages_when_fetching_pages_then_each_page_is_handed_over_before_the_next_is_requested() {
        String firstPage = page(TEMPLATE, "3", List.of(MEMBER_1, MEMBER_2));
        String secondPage = page(TEMPLATE, "3", List.of(MEMBER_3));
        BerlinWfsClient client = clientFor(2, byStartIndex(Map.of(0, firstPage, 2, secondPage)));
        List<String> received = new ArrayList<>();
        List<Integer> requestsAtHandOver = new ArrayList<>();

        client.fetchPages(TYPE_NAME, PROPERTY_NAMES, body -> {
            received.add(body);
            requestsAtHandOver.add(stub.requests().size());
        });

        assertThat(received).containsExactly(firstPage, secondPage);
        assertThat(requestsAtHandOver).containsExactly(1, 2);
        assertThat(stub.requests()).extracting(StubRequest::startIndex).containsExactly(0, 2);
    }

    @Test
    void
            given_the_consumer_fails_on_the_first_page_when_fetching_pages_then_the_failure_propagates_and_no_page_follows() {
        BerlinWfsClient client = clientFor(
                2,
                byStartIndex(Map.of(
                        0, page(TEMPLATE, "3", List.of(MEMBER_1, MEMBER_2)),
                        2, page(TEMPLATE, "3", List.of(MEMBER_3)))));
        IllegalStateException failure = new IllegalStateException("store failed");

        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> client.fetchPages(TYPE_NAME, PROPERTY_NAMES, body -> {
                    throw failure;
                }))
                .isSameAs(failure);
        assertThat(stub.requests()).hasSize(1);
    }

    @Test
    void given_a_null_sort_attribute_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BerlinWfsClient(BerlinWfsSettings.defaults(), WfsStubServer.httpClient(), null));
    }

    @Test
    void given_null_settings_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BerlinWfsClient(null, WfsStubServer.httpClient()));
    }

    @Test
    void given_a_null_http_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BerlinWfsClient(BerlinWfsSettings.defaults(), null));
    }

    private BerlinWfsClient clientFor(int pageSize, Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        HttpClient httpClient = WfsStubServer.httpClient();
        return new BerlinWfsClient(new BerlinWfsSettings(stub.baseUrl(), pageSize, TIMEOUT), httpClient);
    }

    /** Serves the page for the requested STARTINDEX; any other STARTINDEX is answered with HTTP 404. */
    private static Function<StubRequest, StubResponse> byStartIndex(Map<Integer, String> pagesByStartIndex) {
        return request -> {
            String body = pagesByStartIndex.get(request.startIndex());
            return body == null ? StubResponse.status(404, "unexpected STARTINDEX") : StubResponse.ok(body);
        };
    }
}
