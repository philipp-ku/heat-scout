package de.heatscout.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.heatscout.domain.buildingcheck.FactRelation;
import de.heatscout.domain.shared.buildingcheck.GeothermalPermissionType;

// STUB (#114): only so that the tests compile; the implementation adds the API documentation.
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GeothermalPermissionResponse(
        FactStatus status, GeothermalPermissionType permission, FactRelation relation, FactSourceResponse source) {}
