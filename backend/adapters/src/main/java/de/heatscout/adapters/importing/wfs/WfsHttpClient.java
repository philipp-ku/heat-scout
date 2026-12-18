package de.heatscout.adapters.importing.wfs;

import de.heatscout.usecases.importing.HeatSupplySourceException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/** Sends WFS GET requests and waits at most a total timeout for the complete response body. */
public final class WfsHttpClient {

    private static final int HTTP_OK = 200;

    private final HttpClient httpClient;
    private final Duration timeout;

    public WfsHttpClient(HttpClient httpClient, Duration timeout) {
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient must not be null");
        this.timeout = Objects.requireNonNull(timeout, "timeout must not be null");
    }

    /** Builds a request URI from the base URL and the URL-encoded parameters, in their iteration order. */
    public static URI uri(URI baseUrl, Map<String, String> parameters) {
        String query = parameters.entrySet().stream()
                .map(parameter -> encode(parameter.getKey()) + "=" + encode(parameter.getValue()))
                .collect(Collectors.joining("&"));
        return URI.create(baseUrl + "?" + query);
    }

    /**
     * Sends a GET request and returns the response body.
     *
     * @throws HeatSupplySourceException if the status is not 200 (with the text of an exception report, if
     *     any), the response is not complete within the timeout, or the request fails or is interrupted
     */
    public String get(URI uri) {
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(timeout).GET().build();
        HttpResponse<String> response = send(request);
        if (response.statusCode() != HTTP_OK) {
            throw new HeatSupplySourceException("WFS request " + uri + " failed with HTTP status "
                    + response.statusCode()
                    + WfsResponses.exceptionTextOf(response.body())
                            .map(text -> ": " + text)
                            .orElse(""));
        }
        return response.body();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * Sends the request and waits at most the timeout for the complete response. The request timeout of the
     * JDK client alone only covers the time until the response headers arrive.
     */
    private HttpResponse<String> send(HttpRequest request) {
        CompletableFuture<HttpResponse<String>> response =
                httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        try {
            return response.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            throw new HeatSupplySourceException(
                    "WFS request " + request.uri() + " failed: " + e.getCause().getMessage(), e.getCause());
        } catch (TimeoutException e) {
            response.cancel(true);
            String message = "WFS request " + request.uri() + " did not complete within " + timeout;
            throw new HeatSupplySourceException(message, new HttpTimeoutException(message));
        } catch (InterruptedException e) {
            response.cancel(true);
            Thread.currentThread().interrupt();
            throw new HeatSupplySourceException("WFS request " + request.uri() + " was interrupted", e);
        }
    }
}
