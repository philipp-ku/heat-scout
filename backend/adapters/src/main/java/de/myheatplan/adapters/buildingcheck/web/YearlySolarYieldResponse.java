package de.myheatplan.adapters.buildingcheck.web;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Yearly yield of a building as a range (US-308, ADR-0017).
 *
 * @param fromKilowattHours lower end in kWh
 * @param toKilowattHours upper end in kWh
 */
@Schema(
        description = "Electricity that the whole building could supply in a year if all suitable roof areas are"
                + " covered. It is an estimate, given as a range of 15 percent down and up. Both ends are rounded to"
                + " 100 kWh, so they are equal for a very small roof.")
public record YearlySolarYieldResponse(
        @Schema(description = "Lower end of the range in kWh.", requiredMode = Schema.RequiredMode.REQUIRED)
        long fromKilowattHours,

        @Schema(description = "Upper end of the range in kWh.", requiredMode = Schema.RequiredMode.REQUIRED)
        long toKilowattHours) {}
