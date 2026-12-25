package de.heatscout.adapters.buildingcheck.web;

import de.heatscout.domain.buildingcheck.HeatPumpHintLevel;
import de.heatscout.domain.buildingcheck.HeatPumpHintReason;

/**
 * STUB of the test phase of #108: heat pump hint of a Berlin location. The implementer adds the JSON and OpenAPI
 * annotations.
 *
 * @param level the level, or {@code null} if the data do not support one
 * @param reason the rule that applied
 */
public record HeatPumpHintResponse(HeatPumpHintLevel level, HeatPumpHintReason reason) {}
