package de.myheatplan.adapters.search.web;

import de.myheatplan.adapters.shared.web.InvalidLocationException;
import de.myheatplan.adapters.shared.web.LookupLocationMapper;
import de.myheatplan.usecases.search.LookUpHeatSupplyArea;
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
 * {@code POST /api/v1/heat-supply-areas/lookup}: heat supply areas at a location (US-202, US-203). The location is
 * sent only in the body and is neither logged nor stored (ADR-0013, NFR-001, NFR-002).
 */
@RestController
@Tag(name = "Heat supply areas", description = "Heat supply areas of the municipal heat plans of Berlin and Hamburg.")
public class HeatSupplyAreaLookupController {

    private final LookUpHeatSupplyArea lookUpHeatSupplyArea;
    private final LookupLocationMapper locationMapper = new LookupLocationMapper();
    private final LookupResponseMapper responseMapper = new LookupResponseMapper();

    public HeatSupplyAreaLookupController(LookUpHeatSupplyArea lookUpHeatSupplyArea) {
        this.lookUpHeatSupplyArea = lookUpHeatSupplyArea;
    }

    /**
     * Looks up the heat supply areas at the location of the request.
     *
     * @throws InvalidLocationException if the location is missing or not a valid point
     */
    @PostMapping(path = "/api/v1/heat-supply-areas/lookup", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "lookUpHeatSupplyArea",
            summary = "Look up the heat supply areas at a location",
            description = "Returns the area containing the location, or the nearest area within the boundary"
                    + " tolerance, plus one nearby area for each further category within the tolerance (Q-005)."
                    + " \"No information\" is a regular result, not an error. The lookup does not detect the city,"
                    + " so locations outside Berlin and Hamburg return NO_INFORMATION. The location is sent only"
                    + " in the request body and is neither logged nor stored.")
    @ApiResponse(
            responseCode = "200",
            description = "Lookup result: INSIDE, NEAREST or NO_INFORMATION, with the boundary flag set if a"
                    + " nearby area of a different category is included.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = HeatSupplyAreaLookupResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "The body is not readable JSON, or the location is missing or not a GeoJSON Point with"
                    + " a longitude in [-180, 180] and a latitude in [-90, 90]. The problem does not repeat the"
                    + " values.",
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
    public HeatSupplyAreaLookupResponse lookUp(@RequestBody HeatSupplyAreaLookupRequest request) {
        return responseMapper.toResponse(
                lookUpHeatSupplyArea.lookUp(locationMapper.toLookupLocation(request.location())));
    }
}
