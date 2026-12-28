package de.myheatplan.adapters.importing.berlin;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;

/**
 * Connection settings for a Berlin WFS: the heat planning service (DS-BER-01) or the address points (DS-BER-02).
 *
 * @param baseUrl absolute {@code http} or {@code https} URL of the service endpoint
 * @param pageSize number of features requested per page (1 to 1,000,000)
 * @param timeout timeout of each single request, strictly positive
 */
public record BerlinWfsSettings(URI baseUrl, int pageSize, Duration timeout) {

    private static final URI DEFAULT_BASE_URL = URI.create("https://gdi.berlin.de/services/wfs/waermeplanung");
    private static final int DEFAULT_PAGE_SIZE = 5_000;
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(60);
    private static final int MAX_PAGE_SIZE = 1_000_000;
    private static final Set<String> SUPPORTED_SCHEMES = Set.of("http", "https");

    public BerlinWfsSettings {
        Objects.requireNonNull(baseUrl, "baseUrl must not be null");
        Objects.requireNonNull(timeout, "timeout must not be null");
        requireHttpUrl(baseUrl);
        requirePageSizeInRange(pageSize);
        requirePositive(timeout);
    }

    /** Settings for the public Berlin heat planning service: 5,000 features per page and 60 seconds per request. */
    public static BerlinWfsSettings defaults() {
        return new BerlinWfsSettings(DEFAULT_BASE_URL, DEFAULT_PAGE_SIZE, DEFAULT_TIMEOUT);
    }

    private static void requireHttpUrl(URI baseUrl) {
        if (!baseUrl.isAbsolute() || !SUPPORTED_SCHEMES.contains(baseUrl.getScheme())) {
            throw new IllegalArgumentException("baseUrl must be an absolute http or https URL but was " + baseUrl);
        }
    }

    private static void requirePageSizeInRange(int pageSize) {
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "pageSize must be between 1 and " + MAX_PAGE_SIZE + " but was " + pageSize);
        }
    }

    private static void requirePositive(Duration timeout) {
        if (timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive but was " + timeout);
        }
    }
}
