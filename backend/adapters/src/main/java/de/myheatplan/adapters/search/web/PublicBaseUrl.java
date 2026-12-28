package de.myheatplan.adapters.search.web;

import java.net.URI;
import java.util.Set;

/**
 * Public address of the app as the browser sees it, for responses that need absolute URLs (#75, decision 1).
 *
 * @param value absolute {@code http} or {@code https} URL without a trailing slash
 */
public record PublicBaseUrl(String value) {

    private static final Set<String> SCHEMES = Set.of("http", "https");

    /**
     * Checks the address and removes a trailing slash.
     *
     * @throws IllegalArgumentException if it is not an absolute http or https URL, or has a query or fragment
     */
    public PublicBaseUrl {
        if (value == null || !isBaseUrl(URI.create(value))) {
            throw new IllegalArgumentException(
                    "the public base URL must be an absolute http or https URL without query and fragment");
        }
        value = value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private static boolean isBaseUrl(URI uri) {
        return uri.getScheme() != null
                && SCHEMES.contains(uri.getScheme())
                && uri.getHost() != null
                && uri.getRawQuery() == null
                && uri.getRawFragment() == null;
    }
}
