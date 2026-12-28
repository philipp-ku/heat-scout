package de.myheatplan.adapters.importing.hamburg;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;

/**
 * Connection settings for a Hamburg WFS, e.g. the target scenario WFS (DS-HH-04) or {@code HH_WFS_DOG} (DS-HH-05).
 *
 * @param baseUrl absolute {@code http} or {@code https} URL of the service endpoint
 * @param timeout timeout of each single request including the complete body, strictly positive
 * @param downloadDirectory directory for the temporary file that holds the feature response
 */
public record HamburgWfsSettings(URI baseUrl, Duration timeout, Path downloadDirectory) {

    private static final URI DEFAULT_BASE_URL = URI.create("https://geodienste.hamburg.de/wfs_zielszenario_kwp");
    private static final Duration DEFAULT_TIMEOUT = Duration.ofMinutes(5);
    private static final Set<String> SUPPORTED_SCHEMES = Set.of("http", "https");

    public HamburgWfsSettings {
        Objects.requireNonNull(baseUrl, "baseUrl must not be null");
        Objects.requireNonNull(timeout, "timeout must not be null");
        Objects.requireNonNull(downloadDirectory, "downloadDirectory must not be null");
        requireHttpUrl(baseUrl);
        requirePositive(timeout);
    }

    /**
     * Settings for the public service: 5 minutes per request, as the whole layer comes in one response, and
     * downloads into the temporary directory of the JVM.
     */
    public static HamburgWfsSettings defaults() {
        return new HamburgWfsSettings(DEFAULT_BASE_URL, DEFAULT_TIMEOUT, Path.of(System.getProperty("java.io.tmpdir")));
    }

    private static void requireHttpUrl(URI baseUrl) {
        if (!baseUrl.isAbsolute() || !SUPPORTED_SCHEMES.contains(baseUrl.getScheme())) {
            throw new IllegalArgumentException("baseUrl must be an absolute http or https URL but was " + baseUrl);
        }
    }

    private static void requirePositive(Duration timeout) {
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive but was " + timeout);
        }
    }
}
