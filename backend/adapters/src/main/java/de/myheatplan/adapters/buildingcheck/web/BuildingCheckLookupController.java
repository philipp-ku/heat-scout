package de.myheatplan.adapters.buildingcheck.web;

import de.myheatplan.adapters.shared.web.InvalidCityException;
import de.myheatplan.adapters.shared.web.InvalidLocationException;
import de.myheatplan.adapters.shared.web.LookupLocationMapper;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.buildingcheck.LookUpBuildingCheck;
import de.myheatplan.usecases.shared.LookupLocation;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code POST /api/v1/building-check/lookup}: building check facts at a location (US-301, US-302, US-304,
 * US-305, US-306, US-307) and the heat pump hint for Berlin (US-303). The location is sent only in the body and is neither
 * logged nor stored (ADR-0013, NFR-001, NFR-002).
 */
@RestController
@Tag(
        name = "Building check",
        description = "Facts about the buildings and the ground at a location in Berlin or Hamburg.")
public class BuildingCheckLookupController {

    private final LookUpBuildingCheck lookUpBuildingCheck;
    private final LookupLocationMapper locationMapper = new LookupLocationMapper();
    private final BuildingCheckResponseMapper responseMapper = new BuildingCheckResponseMapper();

    public BuildingCheckLookupController(LookUpBuildingCheck lookUpBuildingCheck) {
        this.lookUpBuildingCheck = lookUpBuildingCheck;
    }

    /**
     * Looks up the building check facts of the city at the location of the request.
     *
     * @throws InvalidLocationException if the location is missing or not a valid point
     * @throws InvalidCityException if the city is missing
     */
    @PostMapping(path = "/api/v1/building-check/lookup", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "lookUpBuildingCheck",
            summary = "Look up the building check facts at a location",
            description =
                    "Returns the solar potential for both cities, the heat pump potential and the heating mix for"
                            + " Hamburg, and the predominant building type and age, the geothermal permission, the"
                            + " ground-source yield and a heat pump suitability hint for Berlin."
                            + " The hint is derived from type and age only, no other fact changes it; it is always present for"
                            + " BERLIN and never for HAMBURG, and it is orientation, not advice. No value of the geothermal"
                            + " permission is a permit: the water authority decides every case. The ground-source"
                            + " yield is also given where geothermal use is not permitted and does not imply a permission."
                            + " The heating mix gives the shares of the buildings of the area per type of heating."
                            + " The solar potential describes"
                            + " the single building that contains the location; if none or more than one contains it, there is"
                            + " no information. Every other value describes an area: the area containing the location, or the"
                            + " nearest area within the boundary tolerance. Every value has its source, license and data date."
                            + " NO_INFORMATION is a regular status of a fact, not an error; a location outside the given city"
                            + " has it for every fact. The location is sent only in the request body and is neither logged nor stored.")
    @ApiResponse(
            responseCode = "200",
            description = "Every fact of the city with its status, for BERLIN also the heat pump hint; fields of the"
                    + " other city are omitted.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = BuildingCheckLookupResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "The body is not readable JSON, the city is missing or unknown, or the location is missing or"
                    + " not a GeoJSON Point with a longitude in [-180, 180] and a latitude in [-90, 90]. The problem"
                    + " does not repeat the values.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "406",
            description = "The Accept header allows no JSON representation; the problem is still sent as"
                    + " application/problem+json.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "415",
            description = "The body is not sent as application/json.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(
            responseCode = "500",
            description = "Unexpected error; the problem has a generic detail.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                            schema = @Schema(implementation = ProblemDetail.class)))
    public BuildingCheckLookupResponse lookUp(@RequestBody BuildingCheckLookupRequest request) {
        LookupLocation location = locationMapper.toLookupLocation(request.location());
        City city = requireCity(request.city());
        return responseMapper.toResponse(lookUpBuildingCheck.lookUp(location, city));
    }

    private static City requireCity(City city) {
        if (city == null) {
            throw new InvalidCityException("city must be given");
        }
        return city;
    }
}
