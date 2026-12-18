package de.heatscout.adapters.importing.berlin;

import de.heatscout.usecases.importing.HeatSupplySourceException;
import java.io.StringReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Fetches all features of a layer of the Berlin heat planning WFS 2.0 page by page with {@code COUNT}
 * and {@code STARTINDEX}, sorted by the area key {@code schl5} so that paging is stable.
 */
public final class BerlinWfsClient {

    private static final int HTTP_OK = 200;
    private static final String OWS_NAMESPACE = "http://www.opengis.net/ows/1.1";
    private static final QName FEATURE_COLLECTION =
            new QName(BerlinWfsFeatureParser.WFS_NAMESPACE, "FeatureCollection");
    private static final QName EXCEPTION_REPORT = new QName(OWS_NAMESPACE, "ExceptionReport");
    private static final QName EXCEPTION_TEXT = new QName(OWS_NAMESPACE, "ExceptionText");
    private static final XMLInputFactory INPUT_FACTORY = BerlinWfsFeatureParser.secureInputFactory();

    private final BerlinWfsSettings settings;
    private final HttpClient httpClient;

    public BerlinWfsClient(BerlinWfsSettings settings, HttpClient httpClient) {
        this.settings = Objects.requireNonNull(settings, "settings must not be null");
        this.httpClient = Objects.requireNonNull(httpClient, "httpClient must not be null");
    }

    /**
     * Fetches all pages of a layer.
     *
     * @param typeName qualified feature type name, e.g. {@code waermeplanung:aa_waermeversorgungsgeb_2045}
     * @param propertyNames attributes to fetch; all attributes if empty
     * @return the response bodies of all non-empty pages, in order
     * @throws HeatSupplySourceException if any page cannot be fetched or the pages are inconsistent
     */
    public List<String> fetchAll(String typeName, List<String> propertyNames) {
        List<String> bodies = new ArrayList<>();
        long received = 0;
        Page page = fetchPage(typeName, propertyNames, received);
        String numberMatched = page.numberMatched();
        while (page.hasFeatures()) {
            bodies.add(page.body());
            received += page.numberReturned();
            if (page.isLast(received)) {
                return bodies;
            }
            page = fetchPage(typeName, propertyNames, received);
            requireSameNumberMatched(numberMatched, page, typeName);
        }
        requireAllAnnouncedFeatures(page, received, typeName);
        return bodies;
    }

    private Page fetchPage(String typeName, List<String> propertyNames, long startIndex) {
        HttpRequest request = HttpRequest.newBuilder(pageUri(typeName, propertyNames, startIndex))
                .timeout(settings.timeout())
                .GET()
                .build();
        HttpResponse<String> response = send(request);
        if (response.statusCode() != HTTP_OK) {
            throw new HeatSupplySourceException("WFS request " + request.uri() + " failed with HTTP status "
                    + response.statusCode()
                    + exceptionTextOf(response.body()).map(text -> ": " + text).orElse(""));
        }
        return readPage(response.body());
    }

    private URI pageUri(String typeName, List<String> propertyNames, long startIndex) {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("SERVICE", "WFS");
        parameters.put("VERSION", "2.0.0");
        parameters.put("REQUEST", "GetFeature");
        parameters.put("TYPENAMES", typeName);
        if (!propertyNames.isEmpty()) {
            parameters.put("PROPERTYNAME", String.join(",", propertyNames));
        }
        parameters.put("SORTBY", "schl5 ASC");
        parameters.put("COUNT", String.valueOf(settings.pageSize()));
        parameters.put("STARTINDEX", String.valueOf(startIndex));
        return URI.create(settings.baseUrl() + "?" + queryOf(parameters));
    }

    private static String queryOf(Map<String, String> parameters) {
        return parameters.entrySet().stream()
                .map(parameter -> encode(parameter.getKey()) + "=" + encode(parameter.getValue()))
                .collect(Collectors.joining("&"));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * Sends the request and waits at most the configured timeout for the complete response. The
     * request timeout of the JDK client alone only covers the time until the response headers arrive.
     */
    private HttpResponse<String> send(HttpRequest request) {
        CompletableFuture<HttpResponse<String>> response =
                httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        try {
            return response.get(settings.timeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException e) {
            throw new HeatSupplySourceException(
                    "WFS request " + request.uri() + " failed: " + e.getCause().getMessage(), e.getCause());
        } catch (TimeoutException e) {
            response.cancel(true);
            String message = "WFS request " + request.uri() + " did not complete within " + settings.timeout();
            throw new HeatSupplySourceException(message, new HttpTimeoutException(message));
        } catch (InterruptedException e) {
            response.cancel(true);
            Thread.currentThread().interrupt();
            throw new HeatSupplySourceException("WFS request " + request.uri() + " was interrupted", e);
        }
    }

    private static Page readPage(String body) {
        try {
            XMLStreamReader reader = INPUT_FACTORY.createXMLStreamReader(new StringReader(body));
            try {
                reader.nextTag();
                return pageOf(body, reader);
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            throw new HeatSupplySourceException("WFS response is not well-formed XML: " + e.getMessage(), e);
        }
    }

    private static Page pageOf(String body, XMLStreamReader root) throws XMLStreamException {
        if (EXCEPTION_REPORT.equals(root.getName())) {
            throw new HeatSupplySourceException("WFS answered with an exception report: " + exceptionTexts(root));
        }
        if (!FEATURE_COLLECTION.equals(root.getName())) {
            throw new HeatSupplySourceException("WFS response is not a wfs:FeatureCollection but " + root.getName());
        }
        return new Page(
                body,
                root.getAttributeValue(null, "numberMatched"),
                parseCount(root.getAttributeValue(null, "numberReturned"), "numberReturned"));
    }

    private static Optional<String> exceptionTextOf(String body) {
        try {
            XMLStreamReader reader = INPUT_FACTORY.createXMLStreamReader(new StringReader(body));
            try {
                reader.nextTag();
                return EXCEPTION_REPORT.equals(reader.getName())
                        ? Optional.of(exceptionTexts(reader))
                        : Optional.empty();
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            return Optional.empty();
        }
    }

    private static String exceptionTexts(XMLStreamReader reader) throws XMLStreamException {
        List<String> texts = new ArrayList<>();
        while (reader.hasNext()) {
            if (reader.next() == XMLStreamConstants.START_ELEMENT && EXCEPTION_TEXT.equals(reader.getName())) {
                texts.add(reader.getElementText().strip());
            }
        }
        return String.join("; ", texts);
    }

    private static long parseCount(String value, String attributeName) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new HeatSupplySourceException(
                    "WFS response has no numeric " + attributeName + " but '" + value + "'", e);
        }
    }

    private static void requireSameNumberMatched(String expected, Page page, String typeName) {
        if (!Objects.equals(expected, page.numberMatched())) {
            throw new HeatSupplySourceException("numberMatched of " + typeName + " changed between pages from "
                    + expected + " to " + page.numberMatched());
        }
    }

    private static void requireAllAnnouncedFeatures(Page lastPage, long received, String typeName) {
        OptionalLong announced = lastPage.announcedCount();
        if (announced.isPresent() && received < announced.getAsLong()) {
            throw new HeatSupplySourceException("WFS returned fewer features of " + typeName + " than announced: "
                    + received + " of " + announced.getAsLong());
        }
    }

    /** One page: its body and the paging attributes of its root element. */
    private record Page(String body, String numberMatched, long numberReturned) {

        boolean hasFeatures() {
            return numberReturned > 0;
        }

        /** Whether all announced features are received; never true if numberMatched is not numeric. */
        boolean isLast(long received) {
            OptionalLong announced = announcedCount();
            return announced.isPresent() && received >= announced.getAsLong();
        }

        OptionalLong announcedCount() {
            try {
                return OptionalLong.of(Long.parseLong(numberMatched));
            } catch (NumberFormatException e) {
                return OptionalLong.empty();
            }
        }
    }
}
