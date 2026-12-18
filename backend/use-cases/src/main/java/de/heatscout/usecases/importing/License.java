package de.heatscout.usecases.importing;

import java.net.URI;
import java.util.Objects;
import java.util.Set;

/**
 * License of a data source as listed in {@code docs/data-sources.md}.
 *
 * @param id short identifier of the license, e.g. {@code dl-de/zero-2-0}
 * @param name full name of the license
 * @param url absolute http(s) URL of the license text
 */
public record License(String id, String name, URI url) {

    private static final Set<String> WEB_SCHEMES = Set.of("http", "https");

    public License {
        requireNotBlank(id, "id");
        requireNotBlank(name, "name");
        requireAbsoluteWebUrl(url);
    }

    private static void requireNotBlank(String text, String name) {
        Objects.requireNonNull(text, name + " must not be null");
        if (text.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank but was '" + text + "'");
        }
    }

    private static void requireAbsoluteWebUrl(URI url) {
        Objects.requireNonNull(url, "url must not be null");
        if (!url.isAbsolute() || !WEB_SCHEMES.contains(url.getScheme())) {
            throw new IllegalArgumentException("url must be an absolute http(s) URL but was " + url);
        }
    }
}
