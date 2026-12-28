package de.myheatplan.adapters.importing.wfs;

import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
    private static final int ERROR_BODY_LIMIT = 64 * 1024;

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
        HttpResponse<String> response = send(uri, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != HTTP_OK) {
            throw failed(response, response.body());
        }
        return response.body();
    }

    /**
     * Sends a GET request and streams the response body into the given file, which is created or replaced.
     *
     * @throws HeatSupplySourceException if the status is not 200 (with the text of an exception report at the
     *     beginning of the body, if any), the download is not complete within the timeout, or the request fails
     *     or is interrupted
     */
    public void download(URI uri, Path file) {
        HttpResponse<Path> response = send(uri, HttpResponse.BodyHandlers.ofFile(file));
        if (response.statusCode() != HTTP_OK) {
            throw failed(response, beginningOf(file));
        }
    }

    private static HeatSupplySourceException failed(HttpResponse<?> response, String body) {
        return new HeatSupplySourceException("WFS request " + response.uri() + " failed with HTTP status "
                + response.statusCode()
                + WfsResponses.exceptionTextOf(body).map(text -> ": " + text).orElse(""));
    }

    /** Reads at most the first 64 KiB of an error body, enough for an exception report. */
    private static String beginningOf(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            return new String(in.readNBytes(ERROR_BODY_LIMIT), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new HeatSupplySourceException("WFS error response cannot be read from " + file, e);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * Sends the request and waits at most the timeout for the complete response. The request timeout of the
     * JDK client alone only covers the time until the response headers arrive.
     */
    private <T> HttpResponse<T> send(URI uri, HttpResponse.BodyHandler<T> bodyHandler) {
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(timeout).GET().build();
        CompletableFuture<HttpResponse<T>> response = httpClient.sendAsync(request, bodyHandler);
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
