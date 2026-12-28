package de.myheatplan.adapters.search.web;

import de.myheatplan.domain.search.LookupResultKind;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Result of a heat supply area lookup (#72, decision 3).
 *
 * @param result kind of the result
 * @param boundary whether a nearby area of a different category is part of the result
 * @param areas the primary area first, then the nearby areas; empty for {@code NO_INFORMATION}
 */
@Schema(description = "Result of a heat supply area lookup.")
public record HeatSupplyAreaLookupResponse(
        @Schema(
                description = "INSIDE: an area contains the location. NEAREST: no area contains the location,"
                        + " the nearest area within the boundary tolerance is returned. NO_INFORMATION: no area"
                        + " contains the location or lies within the boundary tolerance; this is also the"
                        + " answer for locations outside Berlin and Hamburg, because the lookup does not"
                        + " detect the city.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        LookupResultKind result,

        @Schema(
                description = "True if the location lies within the boundary tolerance of an area with a"
                        + " different category; the result then contains at least one NEARBY area.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        boolean boundary,

        @ArraySchema(
                arraySchema =
                        @Schema(
                                description = "The primary area (CONTAINS or NEAREST) first, then one NEARBY"
                                        + " area per further category; empty for NO_INFORMATION.",
                                requiredMode = Schema.RequiredMode.REQUIRED))
        List<LookedUpAreaResponse> areas) {}
