package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.adapters.importing.wfs.WfsHttpClient;
import de.myheatplan.adapters.importing.wfs.WfsResponses;
import de.myheatplan.adapters.importing.wfs.WfsResponses.FeatureCollectionHeader;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.function.Consumer;

/**
 * Fetches all features of a layer of a Berlin WFS 2.0 page by page with {@code COUNT} and {@code STARTINDEX}, sorted
 * by a key attribute so that paging is stable: {@code schl5} for the heat supply layers, {@code blocknr} for the
 * building layers, {@code id} for the geothermal permission, {@code adr_ident} for the address points.
 */
public final class BerlinWfsClient {

    /** Sort attribute of the heat supply layers, the area key. */
    private static final String HEAT_SUPPLY_SORT_ATTRIBUTE = "schl5";

    private final BerlinWfsSettings settings;
    private final WfsHttpClient httpClient;
    private final String sortAttribute;

    /** Creates a client for the heat supply layers, sorted by the area key {@code schl5}. */
    public BerlinWfsClient(BerlinWfsSettings settings, HttpClient httpClient) {
        this(settings, httpClient, HEAT_SUPPLY_SORT_ATTRIBUTE);
    }

    /**
     * Creates a client.
     *
     * @param settings connection settings of the service
     * @param httpClient client for the requests
     * @param sortAttribute attribute that orders the features of a layer uniquely, e.g. {@code adr_ident}
     */
    public BerlinWfsClient(BerlinWfsSettings settings, HttpClient httpClient, String sortAttribute) {
        this.settings = Objects.requireNonNull(settings, "settings must not be null");
        this.httpClient = new WfsHttpClient(
                Objects.requireNonNull(httpClient, "httpClient must not be null"), settings.timeout());
        this.sortAttribute = Objects.requireNonNull(sortAttribute, "sortAttribute must not be null");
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
        fetchPages(typeName, propertyNames, bodies::add);
        return bodies;
    }

    /**
     * Fetches all pages of a layer and hands each non-empty page to the consumer before the next page is requested,
     * so only one page is held at a time. An exception of the consumer stops fetching and propagates unchanged.
     *
     * @param typeName qualified feature type name, e.g. {@code adressen_rbs:adressen_rbs}
     * @param propertyNames attributes to fetch; all attributes if empty
     * @param pageConsumer receives the response body of each non-empty page, in order
     * @throws HeatSupplySourceException if any page cannot be fetched or the pages are inconsistent
     */
    public void fetchPages(String typeName, List<String> propertyNames, Consumer<String> pageConsumer) {
        long received = 0;
        Page page = fetchPage(typeName, propertyNames, received);
        String numberMatched = page.numberMatched();
        while (page.hasFeatures()) {
            pageConsumer.accept(page.body());
            received += page.numberReturned();
            if (page.isLast(received)) {
                return;
            }
            page = fetchPage(typeName, propertyNames, received);
            requireSameNumberMatched(numberMatched, page, typeName);
        }
        requireAllAnnouncedFeatures(page, received, typeName);
    }

    private Page fetchPage(String typeName, List<String> propertyNames, long startIndex) {
        String body = httpClient.get(pageUri(typeName, propertyNames, startIndex));
        FeatureCollectionHeader header = WfsResponses.header(body);
        return new Page(body, header.numberMatched(), parseCount(header.numberReturned(), "numberReturned"));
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
        parameters.put("SORTBY", sortAttribute + " ASC");
        parameters.put("COUNT", String.valueOf(settings.pageSize()));
        parameters.put("STARTINDEX", String.valueOf(startIndex));
        return WfsHttpClient.uri(settings.baseUrl(), parameters);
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
