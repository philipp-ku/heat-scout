package de.myheatplan.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.domain.buildingcheck.FactRelation;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * How the buildings of the area at a location are heated (US-304); without a value, only the status is present. The
 * shares are passed on as the source gives them, so they may add up to slightly more or less than 100.
 *
 * @param status whether there is a value
 * @param heatNetworkPercent share of the buildings connected to a heat network in whole percent, or {@code null}
 * @param electricPercent share of the buildings heated with electricity in whole percent, or {@code null}
 * @param biogenicPercent share of the buildings heated with biogenic fuels in whole percent, or {@code null}
 * @param fossilPercent share of the buildings heated with fossil fuels in whole percent, or {@code null}
 * @param unknownPercent share of the buildings whose heating the source does not know in whole percent, or {@code null}
 * @param relation relation of the area to the location, or {@code null}
 * @param source source of the value, or {@code null}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(
        description = "How the buildings of the area at the location are heated, as shares of the buildings per type of"
                + " heating. The shares describe the whole area, not the building at the location. An unknown heating"
                + " is a value of the source, not missing information. The shares are given as delivered and may add up"
                + " to slightly more or less than 100. The values come mostly from the 2022 census.")
public record HeatingMixResponse(
        @Schema(
                description = "AVAILABLE: the fact has a value. NO_INFORMATION: there is no value for the location;"
                        + " all other fields are omitted.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        FactStatus status,

        @Schema(
                description = "Share of the buildings connected to a heat network or a building network, in whole"
                        + " percent (0 to 100). 0 is a value.")
        Integer heatNetworkPercent,

        @Schema(
                description = "Share of the buildings heated with electricity, in whole percent (0 to 100). It includes"
                        + " heat pumps and night storage heaters, so it is not the share of heat pumps. 0 is a value.")
        Integer electricPercent,

        @Schema(
                description = "Share of the buildings heated with biogenic fuels such as wood, pellets or biomethane,"
                        + " in whole percent (0 to 100). 0 is a value.")
        Integer biogenicPercent,

        @Schema(
                description = "Share of the buildings heated with natural gas, oil or coal, in whole percent (0 to"
                        + " 100). 0 is a value.")
        Integer fossilPercent,

        @Schema(
                description = "Share of the buildings whose heating the source does not know, in whole percent (0 to"
                        + " 100). 0 and 100 are values.")
        Integer unknownPercent,

        @Schema(
                description = "CONTAINS: the area of the value contains the location. NEAREST: no area contains the"
                        + " location, the value is that of the nearest area within the boundary tolerance.")
        FactRelation relation,

        @Schema(description = "Source of the value.") FactSourceResponse source) {}
