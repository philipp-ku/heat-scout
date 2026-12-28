package de.myheatplan.adapters.importing.wfs;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

/**
 * Test support: local stand-in for a WFS (Berlin, Hamburg) on 127.0.0.1 with a random port. Records
 * every request with its decoded query parameters and answers through a responder function. Not
 * production code.
 */
public final class WfsStubServer implements AutoCloseable {

    public static final String PATH = "/wfs";
    public static final String CONTENT_TYPE = "text/xml; subtype=gml/3.2";

    private final HttpServer server;
    private final ExecutorService executor;
    private final List<StubRequest> requests = new CopyOnWriteArrayList<>();

    private WfsStubServer(Function<StubRequest, StubResponse> responder) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        executor = Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.createContext("/", exchange -> handle(exchange, responder));
        server.start();
    }

    public static WfsStubServer start(Function<StubRequest, StubResponse> responder) {
        try {
            return new WfsStubServer(responder);
        } catch (IOException e) {
            throw new IllegalStateException("could not start WFS stub", e);
        }
    }

    /** HTTP client that never uses the proxy configured for the JVM. */
    public static HttpClient httpClient() {
        return HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build();
    }

    public URI baseUrl() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + PATH);
    }

    public List<StubRequest> requests() {
        return List.copyOf(requests);
    }

    @Override
    public void close() {
        executor.shutdownNow();
        server.stop(0);
    }

    private void handle(HttpExchange exchange, Function<StubRequest, StubResponse> responder) throws IOException {
        try (exchange) {
            StubRequest request = new StubRequest(
                    exchange.getRequestMethod(),
                    exchange.getRequestURI().getPath(),
                    decodeQuery(exchange.getRequestURI().getRawQuery()));
            requests.add(request);
            StubResponse response = responder.apply(request);
            if (!sleep(response.delay())) {
                return;
            }
            if (!response.bodyStall().isZero()) {
                stallAfterHeaders(exchange, response);
                return;
            }
            byte[] body = response.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", CONTENT_TYPE);
            exchange.sendResponseHeaders(response.status(), body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            }
        }
    }

    /** Sends the headers of a response with a body, then waits without sending any body byte. */
    private static void stallAfterHeaders(HttpExchange exchange, StubResponse response) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", CONTENT_TYPE);
        exchange.sendResponseHeaders(response.status(), 0);
        exchange.getResponseBody().flush();
        sleep(response.bodyStall());
    }

    private static boolean sleep(Duration delay) {
        if (delay.isZero()) {
            return true;
        }
        try {
            Thread.sleep(delay);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static Map<String, String> decodeQuery(String rawQuery) {
        Map<String, String> parameters = new LinkedHashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return parameters;
        }
        for (String pair : rawQuery.split("&")) {
            int separator = pair.indexOf('=');
            String name = separator < 0 ? pair : pair.substring(0, separator);
            String value = separator < 0 ? "" : pair.substring(separator + 1);
            // A parameter sent twice is kept with both values so that assertions show it.
            parameters.merge(decode(name), decode(value), (first, second) -> first + "|" + second);
        }
        return Collections.unmodifiableMap(parameters);
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    /** One received request with its decoded query parameters. */
    public record StubRequest(String method, String path, Map<String, String> parameters) {

        public String parameter(String name) {
            return parameters.get(name);
        }

        public int startIndex() {
            return Integer.parseInt(parameters.getOrDefault("STARTINDEX", "-1"));
        }
    }

    /**
     * Response of the stub; {@code delay} is waited before answering. If {@code bodyStall} is not zero,
     * the headers are sent and then the stub waits that long without sending the body.
     */
    public record StubResponse(int status, String body, Duration delay, Duration bodyStall) {

        public static StubResponse ok(String body) {
            return new StubResponse(200, body, Duration.ZERO, Duration.ZERO);
        }

        public static StubResponse status(int status, String body) {
            return new StubResponse(status, body, Duration.ZERO, Duration.ZERO);
        }

        /** HTTP 200 whose headers arrive at once but whose body does not arrive within {@code stall}. */
        public static StubResponse stallingAfterHeaders(Duration stall) {
            return new StubResponse(200, "", Duration.ZERO, stall);
        }

        public StubResponse delayedBy(Duration delay) {
            return new StubResponse(status, body, delay, bodyStall);
        }
    }
}
