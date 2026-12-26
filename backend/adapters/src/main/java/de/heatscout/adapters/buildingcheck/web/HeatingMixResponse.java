package de.heatscout.adapters.buildingcheck.web;

import de.heatscout.domain.buildingcheck.FactRelation;

/** STUB (#111): only so that the tests compile; JSON behaviour and schema documentation are still missing. */
public record HeatingMixResponse(
        FactStatus status,
        Integer heatNetworkPercent,
        Integer electricPercent,
        Integer biogenicPercent,
        Integer fossilPercent,
        Integer unknownPercent,
        FactRelation relation,
        FactSourceResponse source) {}
