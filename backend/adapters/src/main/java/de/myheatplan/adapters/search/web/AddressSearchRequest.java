package de.myheatplan.adapters.search.web;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Body of an address search; the typed text is sent only in the body, never in the URL (ADR-0013). It is personal
 * data, so {@link #toString()} does not show it; Spring logs request bodies at DEBUG through it (NFR-001, NFR-002).
 *
 * @param query the typed address text
 */
@Schema(description = "Address text to search.")
public record AddressSearchRequest(
        @Schema(
                description = "Typed address text, e.g. street and house number, optionally with postcode and"
                        + " city. Between 3 and 100 characters after normalisation (lower case, umlauts"
                        + " transliterated, punctuation removed, whitespace collapsed).",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String query) {

    @Override
    public String toString() {
        return "AddressSearchRequest[query=<redacted>]";
    }
}
