package de.myheatplan.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.domain.buildingcheck.HeatPumpHintLevel;
import de.myheatplan.domain.buildingcheck.HeatPumpHintReason;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Heat pump hint of a Berlin location (US-303). It does not repeat the values it is based on, because they are in the
 * same response.
 *
 * @param level the level, or {@code null} if the data do not support one
 * @param reason the rule that applied
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(
        description = "Hint on how suitable the area at the location is for heat pumps, derived by MyHeatPlan from"
                + " buildingType and buildingAge of the same response. It is orientation, not advice, and describes the"
                + " area, not the single building.")
public record HeatPumpHintResponse(
        @Schema(
                description = "GOOD_CONDITIONS: a heat pump is usually a realistic option here. POSSIBLE: possible, but"
                        + " the building needs a closer look. MORE_COMPLEX: more effort is likely and needs an"
                        + " individual check. Omitted if the data do not support a statement; this does not mean that"
                        + " a heat pump is unsuitable.")
        HeatPumpHintLevel level,

        @Schema(
                description = "Rule that led to the hint. HOUSES_FROM_1979 (uses type and age): mostly detached or"
                        + " terraced houses, mostly built from 1979 on. HOUSES_OLDER_OR_MIXED_AGE (uses type and age):"
                        + " mostly detached or terraced houses, built before 1979 or of various ages."
                        + " APARTMENTS_FROM_1979 (uses type and age): mostly apartment buildings, mostly built from"
                        + " 1979 on. APARTMENTS_OLDER_OR_MIXED_AGE (uses type and age): mostly apartment buildings,"
                        + " built before 1979 or of various ages. NON_RESIDENTIAL_BUILDINGS (uses type): mostly"
                        + " non-residential buildings, no level. BUILDING_TYPE_UNKNOWN (uses type): the type is"
                        + " UNKNOWN or has NO_INFORMATION, no level. BUILDING_AGE_UNKNOWN (uses type and age): mostly"
                        + " residential buildings, but the age is NO_RESIDENTIAL_BUILDINGS or has NO_INFORMATION, no"
                        + " level. So a value stated as unknown by the source and a missing value have the same reason;"
                        + " the status of the input tells them apart. The inputs are buildingType (type) and"
                        + " buildingAge (age) of the same response, each with its source and data date.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        HeatPumpHintReason reason) {}
