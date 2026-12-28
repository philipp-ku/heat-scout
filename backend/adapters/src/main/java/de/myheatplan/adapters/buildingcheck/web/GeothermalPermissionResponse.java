package de.myheatplan.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.domain.buildingcheck.FactRelation;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermissionType;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What the source says about the permission of geothermal use at a location (US-305); without a value, only the status
 * is present. No value is a permit.
 *
 * @param status whether there is a value
 * @param permission the permission type, or {@code null}
 * @param relation relation of the area to the location, or {@code null}
 * @param source source of the value, or {@code null}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(
        description = "Whether geothermal use can be permitted in the area at the location, and with which measures. No"
                + " value is a permit: the information is orientation, and the water authority decides every case.")
public record GeothermalPermissionResponse(
        @Schema(
                description = "AVAILABLE: the fact has a value. NO_INFORMATION: there is no value for the location;"
                        + " all other fields are omitted.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        FactStatus status,

        @Schema(
                description = "Permission type as stated by the source; no value is a permit. NO_FURTHER_MEASURES:"
                        + " geothermal use can be permitted in principle, the source names no further measures."
                        + " FIRST_BOREHOLE_SUPERVISED: it can be permitted in principle, at least the first borehole"
                        + " must be supervised by a geologist. ALL_BOREHOLES_SUPERVISED_AND_MONITORED: it can be"
                        + " permitted in principle, all boreholes must be supervised by a geologist and their sealing"
                        + " must be monitored automatically and documented. NOT_PERMITTED: geothermal use is not"
                        + " permitted, the place is in a water protection area. WATER: the source lists the place as"
                        + " water and gives no information about the permission.")
        GeothermalPermissionType permission,

        @Schema(
                description = "CONTAINS: the area of the value contains the location. NEAREST: no area contains the"
                        + " location, the value is that of the nearest area within the boundary tolerance.")
        FactRelation relation,

        @Schema(description = "Source of the value.") FactSourceResponse source) {}
