package de.myheatplan.adapters.search.web;

import de.myheatplan.domain.search.AddressQuery;
import de.myheatplan.usecases.search.SearchAddress;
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
 * {@code POST /api/v1/addresses/search}: searches an address in Berlin and Hamburg (US-201, US-204). The typed text
 * is sent only in the body and is neither logged nor stored (ADR-0013, NFR-001, NFR-002).
 */
@RestController
@Tag(name = "Addresses", description = "Address search in the official address data of Berlin and Hamburg.")
public class AddressSearchController {

    private static final String INVALID_QUERY =
            "The query must have between 3 and 100 letters, digits and spaces after normalisation.";

    private final SearchAddress searchAddress;
    private final AddressSearchResponseMapper responseMapper = new AddressSearchResponseMapper();

    public AddressSearchController(SearchAddress searchAddress) {
        this.searchAddress = searchAddress;
    }

    /**
     * Searches the addresses that match or resemble the query of the request.
     *
     * @throws InvalidSearchQueryException if the query is missing or has too few or too many characters
     */
    @PostMapping(path = "/api/v1/addresses/search", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "searchAddress",
            summary = "Search an address in Berlin and Hamburg",
            description = "Searches the official address data of Berlin and Hamburg by trigram similarity, so"
                    + " small typos, missing umlauts and \"Str.\"/\"Straße\" variants are found. MATCH, CANDIDATES,"
                    + " NOT_FOUND and OUTSIDE_COVERAGE are regular results, not errors. The typed text is sent"
                    + " only in the request body and is neither logged nor stored.")
    @ApiResponse(
            responseCode = "200",
            description = "Search result: MATCH with exactly one address, CANDIDATES with ranked addresses,"
                    + " NOT_FOUND or OUTSIDE_COVERAGE without addresses. NOT_FOUND and OUTSIDE_COVERAGE let the"
                    + " client show that only Berlin and Hamburg are covered.",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = AddressSearchResponse.class)))
    @ApiResponse(
            responseCode = "400",
            description = "The body is not readable JSON, or the query is missing or has fewer than 3 or more"
                    + " than 100 characters after normalisation. The problem does not repeat the query.",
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
    public AddressSearchResponse search(@RequestBody AddressSearchRequest request) {
        return responseMapper.toResponse(searchAddress.search(toQuery(request.query())));
    }

    private static AddressQuery toQuery(String query) {
        if (query == null) {
            throw new InvalidSearchQueryException(INVALID_QUERY);
        }
        try {
            return AddressQuery.parse(query);
        } catch (IllegalArgumentException invalid) {
            throw new InvalidSearchQueryException(INVALID_QUERY);
        }
    }
}
