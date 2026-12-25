package de.heatscout.adapters.buildingcheck.web;

import de.heatscout.domain.buildingcheck.FactRelation;
import de.heatscout.domain.shared.buildingcheck.GroundSourceYieldClass;

/** STUB (#142): only so that the tests compile; JSON rules and OpenAPI descriptions are still missing. */
public record GroundSourceYieldResponse(
        FactStatus status,
        GroundSourceYieldClass yieldClass,
        Integer boreholeDepthMetres,
        Integer operatingHoursPerYear,
        FactRelation relation,
        FactSourceResponse source) {}
