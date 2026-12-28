package de.myheatplan.adapters.search.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Result of a nearest address request (US-206).
 *
 * @param result kind of the result
 * @param address the nearest address for {@code FOUND}, or {@code null} for {@code NONE_NEARBY}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Result of a nearest address request.")
public record NearestAddressResponse(
        @Schema(
                description = "FOUND: an address lies within the maximum distance of the point. NONE_NEARBY: no"
                        + " address of Berlin or Hamburg lies within the maximum distance.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        NearestAddressResultKind result,

        @Schema(description = "The nearest address for FOUND; omitted for NONE_NEARBY.")
        FoundAddressResponse address) {}
