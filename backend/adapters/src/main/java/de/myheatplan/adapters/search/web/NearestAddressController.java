package de.myheatplan.adapters.search.web;

import de.myheatplan.adapters.shared.web.InvalidLocationException;
import de.myheatplan.adapters.shared.web.LookupLocationMapper;
import de.myheatplan.domain.search.LocatedAddress;
import de.myheatplan.usecases.search.FindNearestAddress;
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
 * {@code POST /api/v1/addresses/nearest}: nearest address to a point on the map (US-206). The point is sent only in
 * the body; neither the point nor the address is logged or stored (ADR-0013, NFR-001, NFR-002).
 */
@RestController
@Tag(name = "Addresses")
public class NearestAddressController {

    private final FindNearestAddress findNearestAddress;
    private final LookupLocationMapper locationMapper = new LookupLocationMapper();
    private final FoundAddressMapper addressMapper = new FoundAddressMapper();

    public NearestAddressController(FindNearestAddress findNearestAddress) {
        this.findNearestAddress = findNearestAddress;
    }

    /**
     * Finds the nearest address to the point of the request.
     *
     * @throws InvalidLocationException if the location is missing or not a valid point
     */
    @PostMapping(path = "/api/v1/addresses/nearest", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "findNearestAddress",
            summary = "Find the nearest address to a point",
            description = "Returns the address of the official address data of Berlin and Hamburg with the smallest"
                    + " distance in metres to the point, up to a configured maximum distance (50 m by default)."
                    + " NONE_NEARBY is a regular result, not an error. The point is sent only in the request body;"
                    + " neither the point nor the address is logged or stored.")
    @ApiResponse(
            responseCode = "200",
            description = "FOUND with the nearest address, or NONE_NEARBY without an address.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = NearestAddressResponse.class)))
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
    public NearestAddressResponse findNearest(@RequestBody NearestAddressRequest request) {
        return findNearestAddress
                .find(locationMapper.toLookupLocation(request.location()))
                .map(this::found)
                .orElseGet(() -> new NearestAddressResponse(NearestAddressResultKind.NONE_NEARBY, null));
    }

    private NearestAddressResponse found(LocatedAddress nearest) {
        return new NearestAddressResponse(
                NearestAddressResultKind.FOUND, addressMapper.toFoundAddress(nearest.address(), nearest.location()));
    }
}
