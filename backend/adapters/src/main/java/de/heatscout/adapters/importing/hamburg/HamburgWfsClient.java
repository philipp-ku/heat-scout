package de.heatscout.adapters.importing.hamburg;

import de.heatscout.adapters.importing.wfs.WfsHttpClient;
import de.heatscout.adapters.importing.wfs.WfsResponses;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Fetches the layer {@code de.hh.up:zielszenario} of the Hamburg target scenario WFS 2.0 (DS-HH-04). The
 * service does not support paging, so the whole layer is fetched with one GetFeature request; a preceding
 * {@code RESULTTYPE=hits} request gives the number of features, which the GetFeature response does not.
 */
public final class HamburgWfsClient {

    private static final String TYPE_NAME = "de.hh.up:zielszenario";
    private static final Pattern COUNT = Pattern.compile("\\d{1,18}");
    private static final String TEMP_FILE_PREFIX = "heatscout-wfs-";

    private final HamburgWfsSettings settings;
    private final WfsHttpClient httpClient;

    public HamburgWfsClient(HamburgWfsSettings settings, HttpClient httpClient) {
        this.settings = Objects.requireNonNull(settings, "settings must not be null");
        this.httpClient = new WfsHttpClient(
                Objects.requireNonNull(httpClient, "httpClient must not be null"), settings.timeout());
    }

    /**
     * Fetches the number of features and then all features of the layer. The feature response is downloaded
     * into a temporary file in the download directory, so it is never held in memory as a whole; the reader
     * gets a buffered stream on that file. The file is deleted when this method returns or fails.
     *
     * @param featureReader reads the {@code wfs:FeatureCollection}; its exceptions propagate unchanged
     * @return the number of features announced by the hits request
     * @throws HeatSupplySourceException if a request fails, the hits response has no non-negative {@code
     *     numberMatched}, the feature response is not a {@code wfs:FeatureCollection} or the temporary file
     *     cannot be written or read
     */
    public long fetchAll(Consumer<InputStream> featureReader) {
        long announcedCount = fetchCount();
        try (TemporaryFile download = createTempFile()) {
            httpClient.download(WfsHttpClient.uri(settings.baseUrl(), getFeatureParameters()), download.path());
            requireFeatureCollection(download.path());
            read(download.path(), featureReader);
            return announcedCount;
        }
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

    private TemporaryFile createTempFile() {
        try {
            return new TemporaryFile(Files.createTempFile(settings.downloadDirectory(), TEMP_FILE_PREFIX, ".xml"));
        } catch (IOException e) {
            throw new HeatSupplySourceException(
                    "temporary file for " + TYPE_NAME + " cannot be created in " + settings.downloadDirectory(), e);
        }
    }

    private static void requireFeatureCollection(Path file) {
        read(file, WfsResponses::header);
    }

    private static void read(Path file, Consumer<InputStream> reader) {
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file))) {
            reader.accept(in);
        } catch (IOException e) {
            throw new HeatSupplySourceException("downloaded response " + file + " cannot be read", e);
        }
    }

    /** File that is deleted when closed, also if the work with it failed. */
    private record TemporaryFile(Path path) implements AutoCloseable {

        @Override
        public void close() {
            try {
                Files.deleteIfExists(path);
            } catch (IOException e) {
                throw new HeatSupplySourceException("temporary file " + path + " cannot be deleted", e);
            }
        }
    }
}
