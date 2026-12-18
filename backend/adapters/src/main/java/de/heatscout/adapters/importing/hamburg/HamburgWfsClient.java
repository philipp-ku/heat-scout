package de.heatscout.adapters.importing.hamburg;

import de.heatscout.adapters.importing.wfs.WfsHttpClient;
import de.heatscout.adapters.importing.wfs.WfsResponses;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import java.net.http.HttpClient;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Fetches the layer {@code de.hh.up:zielszenario} of the Hamburg target scenario WFS 2.0 (DS-HH-04). The
 * service does not support paging, so the whole layer is fetched with one GetFeature request; a preceding
 * {@code RESULTTYPE=hits} request gives the number of features, which the GetFeature response does not.
 */
public final class HamburgWfsClient {

    private static final String TYPE_NAME = "de.hh.up:zielszenario";
    private static final Pattern COUNT = Pattern.compile("\\d{1,18}");

    private final HamburgWfsSettings settings;
    private final WfsHttpClient httpClient;

    public HamburgWfsClient(HamburgWfsSettings settings, HttpClient httpClient) {
        this.settings = Objects.requireNonNull(settings, "settings must not be null");
        this.httpClient = new WfsHttpClient(
                Objects.requireNonNull(httpClient, "httpClient must not be null"), settings.timeout());
    }

    /**
     * Fetches the number of features and then all features of the layer.
     *
     * @throws HeatSupplySourceException if a request fails, the hits response has no non-negative {@code
     *     numberMatched} or the feature response is not a {@code wfs:FeatureCollection}
     */
    public HamburgWfsResponse fetchAll() {
        long announcedCount = fetchCount();
        String body = httpClient.get(WfsHttpClient.uri(settings.baseUrl(), getFeatureParameters()));
        WfsResponses.header(body);
        return new HamburgWfsResponse(announcedCount, body);
    }

    private long fetchCount() {
        Map<String, String> parameters = getFeatureParameters();
        parameters.put("RESULTTYPE", "hits");
        String body = httpClient.get(WfsHttpClient.uri(settings.baseUrl(), parameters));
        return parseCount(WfsResponses.header(body).numberMatched());
    }

    private static Map<String, String> getFeatureParameters() {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("SERVICE", "WFS");
        parameters.put("VERSION", "2.0.0");
        parameters.put("REQUEST", "GetFeature");
        parameters.put("TYPENAMES", TYPE_NAME);
        return parameters;
    }

    private static long parseCount(String numberMatched) {
        if (numberMatched == null || !COUNT.matcher(numberMatched).matches()) {
            throw new HeatSupplySourceException("WFS hits response of " + TYPE_NAME
                    + " has no non-negative numberMatched but '" + numberMatched + "'");
        }
        return Long.parseLong(numberMatched);
    }

    /**
     * Response of the target scenario layer.
     *
     * @param announcedCount number of features announced by the hits request
     * @param body complete GetFeature response, a {@code wfs:FeatureCollection}
     */
    public record HamburgWfsResponse(long announcedCount, String body) {}
}
