package de.myheatplan.adapters.search.web;

import de.myheatplan.domain.search.AddressSearchResultKind;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Result of an address search (#71, decision 2).
 *
 * @param result kind of the result
 * @param addresses one address for {@code MATCH}, the ranked addresses for {@code CANDIDATES}, else empty
 */
@Schema(description = "Result of an address search.")
public record AddressSearchResponse(
        @Schema(
                description = "MATCH: exactly one address matches the query. CANDIDATES: addresses that resemble"
                        + " the query, best first. NOT_FOUND: no address of Berlin or Hamburg resembles the query;"
                        + " the address may lie outside the covered cities. OUTSIDE_COVERAGE: the query contains a"
                        + " postcode that no address of Berlin or Hamburg has.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        AddressSearchResultKind result,

        @ArraySchema(
                arraySchema =
                        @Schema(
                                description = "One address for MATCH, at most 20 ranked addresses for CANDIDATES"
                                        + " (configurable), empty for NOT_FOUND and OUTSIDE_COVERAGE.",
                                requiredMode = Schema.RequiredMode.REQUIRED))
        List<FoundAddressResponse> addresses) {}
