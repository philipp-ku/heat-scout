package de.myheatplan.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.domain.shared.buildingcheck.SolarNote;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Solar potential of the building that contains the location (US-306, ADR-0016); without a value, only the status is
 * present. There is no relation, because the value of another building is never used.
 *
 * @param status whether there is a value
 * @param suitableRoof whether the data show a suitable roof area, or {@code null}
 * @param peakPowerKilowatts possible power in kWp, or {@code null}
 * @param suitableAreaSquareMetres suitable roof area in m², or {@code null}
 * @param monument whether the building is marked as a monument, or {@code null}
 * @param calculatorUrl page of the building in the city's solar calculator, or {@code null}
 * @param note what the user should know about the values, or {@code null}
 * @param yearlyYield yearly yield of the building, or {@code null}
 * @param roofSides roof sides grouped by direction, or {@code null}
 * @param source source of the value, or {@code null}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(
        description = "Solar potential of the roof of the building that contains the location. It has no relation,"
                + " because the value always belongs to this building and never to one nearby. It is for the whole"
                + " building, even if the building has several addresses, and it is a calculated estimate, not advice.")
public record SolarPotentialResponse(
        @Schema(
                description = "AVAILABLE: the fact has a value. NO_INFORMATION: the location is not inside exactly one"
                        + " building, or the source gives no usable value for it; all other fields are omitted.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        FactStatus status,

        @Schema(
                description = "Whether the data show a suitable roof area, which means that the calculated power is"
                        + " above 0.")
        Boolean suitableRoof,

        @Schema(
                description = "Possible peak power of the whole building in kWp. The source of Hamburg states"
                        + " this unit; for Berlin it is inferred from the data. Omitted if suitableRoof is false.")
        Double peakPowerKilowatts,

        @Schema(
                description = "Suitable roof area of the whole building in m². The source of Hamburg states"
                        + " this unit; for Berlin it is inferred from the data. Omitted if suitableRoof is false, or if"
                        + " the area is missing or contradicts the power.")
        Double suitableAreaSquareMetres,

        @Schema(
                description = "Whether the data mark the building as a monument; omitted if the source gives no usable"
                        + " value, which is always the case for Hamburg.")
        Boolean monument,

        @Schema(
                description = "Page of the building in the solar calculator of the city; omitted if the source gives"
                        + " no usable link.")
        String calculatorUrl,

        @Schema(
                description =
                        "Note about the values that the user should know. AREA_CONTRADICTS_POWER: the source gives"
                                + " a roof area that does not match the power, so the area is omitted. Omitted if there is no"
                                + " note or if suitableRoof is false.")
        SolarNote note,

        @Schema(
                description = "Electricity that the building could supply in a year. Omitted if suitableRoof is false"
                        + " or if the data have no usable roof sides.")
        YearlySolarYieldResponse yearlyYield,

        @ArraySchema(
                arraySchema =
                        @Schema(
                                description = "All suitable roof sides of the building, grouped by direction, the"
                                        + " largest share of the power first. Omitted if suitableRoof is false or if"
                                        + " the data have no usable roof sides."))
        List<RoofSideGroupResponse> roofSides,

        @Schema(description = "Source of the value.") FactSourceResponse source) {}
