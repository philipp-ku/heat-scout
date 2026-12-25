package de.heatscout.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * STUB for #141: only the agreed fields, still without the schema descriptions.
 *
 * @param status whether there is a value
 * @param suitableRoof whether the data show a suitable roof area, or {@code null}
 * @param peakPowerKilowatts possible power in kWp, or {@code null}
 * @param suitableAreaSquareMetres suitable roof area in m², or {@code null}
 * @param monument whether the building is marked as a monument, or {@code null}
 * @param calculatorUrl page of the city's solar calculator, or {@code null}
 * @param source source of the value, or {@code null}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SolarPotentialResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FactStatus status,
        Boolean suitableRoof,
        Double peakPowerKilowatts,
        Double suitableAreaSquareMetres,
        Boolean monument,
        String calculatorUrl,
        FactSourceResponse source) {}
