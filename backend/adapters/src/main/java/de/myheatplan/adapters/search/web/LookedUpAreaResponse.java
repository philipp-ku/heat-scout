package de.myheatplan.adapters.search.web;

import de.myheatplan.domain.search.AreaRelation;
import de.myheatplan.domain.shared.heatsupply.City;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * An area of a lookup result with its full outlook.
 *
 * @param relation relation of the area to the location
 * @param city city of the heat plan
 * @param sourceId id of the data source (docs/data-sources.md)
 * @param areaKey key of the area in the data source
 * @param statements outlook statements in ascending reference year
 * @param uncoveredYears years of the planning horizon 2025–2045 without a statement
 */
@Schema(description = "Heat supply area of a lookup result with its outlook statements.")
public record LookedUpAreaResponse(
        @Schema(
                description = "CONTAINS: the area contains the location. NEAREST: the nearest area, no area"
                        + " contains the location. NEARBY: a further area of a different category within the"
                        + " boundary tolerance.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        AreaRelation relation,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) City city,

        @Schema(description = "Id of the data source.", requiredMode = Schema.RequiredMode.REQUIRED)
        String sourceId,

        @Schema(description = "Key of the area in the data source.", requiredMode = Schema.RequiredMode.REQUIRED)
        String areaKey,

        @ArraySchema(
                arraySchema =
                        @Schema(
                                description = "Outlook statements in ascending reference year.",
                                requiredMode = Schema.RequiredMode.REQUIRED))
        List<SupplyStatementResponse> statements,

        @ArraySchema(
                arraySchema =
                        @Schema(
                                description = "Years of the planning horizon 2025, 2030, 2035, 2040 and 2045"
                                        + " for which the heat plan makes no statement; nothing is derived"
                                        + " for them.",
                                requiredMode = Schema.RequiredMode.REQUIRED))
        List<Integer> uncoveredYears) {}
