package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import de.myheatplan.adapters.shared.web.InvalidCityException;
import de.myheatplan.adapters.shared.web.InvalidLocationException;
import de.myheatplan.adapters.shared.web.LookupLocationMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

/**
 * Problem details of the search API (#72, #71, ADR-0013, RFC 9457): an invalid location or search query is a 400, an
 * unreadable body a 400 with a generic detail, anything unexpected a 500 with a generic detail; nothing from the
 * request or the exception message is echoed (NFR-001, NFR-002). That nothing is logged is checked end to end by the
 * log capture tests of the API in {@code app-api}.
 */
class ApiProblemHandlerTest {

    private final ApiProblemHandler handler = new ApiProblemHandler();

    @Test
    void given_an_invalid_location_when_handled_then_it_is_a_400_problem_without_the_values() {
        InvalidLocationException invalid = catchThrowableOfType(
                InvalidLocationException.class,
                () -> new LookupLocationMapper()
                        .toLookupLocation(new GeoJsonGeometry("Point", List.of(180.0001, 52.51234))));

        ProblemDetail problem = handler.handleInvalidLocation(invalid);

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getDetail()).isNotBlank().doesNotContain("180.0001", "52.5123");
    }

    /** #104: the building check lookup without a city. */
    @Test
    void given_an_invalid_city_when_handled_then_it_is_a_400_problem_with_the_message_of_the_exception() {
        ProblemDetail problem = handler.handleInvalidCity(new InvalidCityException("city must be given"));

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getDetail()).isEqualTo("city must be given");
    }

    @Test
    void given_an_unexpected_exception_when_handled_then_it_is_a_500_problem_with_a_generic_detail() {
        IllegalStateException unexpected =
                new IllegalStateException("query failed for POINT(13.40123 52.51234) at db-host:5432");

        ProblemDetail problem = handler.handleUnexpected(unexpected);

        assertThat(problem.getStatus()).isEqualTo(500);
        assertThat(problem.getDetail())
                .isNotBlank()
                .doesNotContain("13.4012", "52.5123", "POINT", "db-host", "query failed");
    }

    @Test
    void given_an_invalid_search_query_when_handled_then_it_is_a_400_problem_without_the_typed_text() {
        InvalidSearchQueryException invalid = catchThrowableOfType(
                InvalidSearchQueryException.class,
                () -> new AddressSearchController(null).search(new AddressSearchRequest("Qz")));

        ProblemDetail problem = handler.handleInvalidSearchQuery(invalid);

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getDetail()).isNotBlank().doesNotContainIgnoringCase("qz");
    }

    @Test
    void given_an_unreadable_body_with_the_typed_text_in_the_parser_message_when_handled_then_the_detail_is_generic() {
        HttpMessageNotReadableException unreadable = new HttpMessageNotReadableException(
                "JSON parse error: Unrecognized token 'Quendelstieg': was expecting (JSON String, Number, Array,"
                        + " Object or token 'null', 'true' or 'false')",
                new MockHttpInputMessage("{\"query\": Quendelstieg 173k}".getBytes(StandardCharsets.UTF_8)));

        ResponseEntity<Object> response = handler.handleHttpMessageNotReadable(
                unreadable,
                new HttpHeaders(),
                HttpStatus.BAD_REQUEST,
                new ServletWebRequest(new MockHttpServletRequest("POST", "/api/v1/addresses/search")));

        assertThat(response).isNotNull();
        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isInstanceOfSatisfying(ProblemDetail.class, problem -> {
            assertThat(problem.getStatus()).isEqualTo(400);
            assertThat(problem.getDetail())
                    .isNotBlank()
                    .doesNotContainIgnoringCase("quendel")
                    .doesNotContain("173k", "Unrecognized token", "JSON parse error");
        });
    }

    /** #75: a tile outside the zoom range or grid; tile coordinates can show where a user looks (NFR-001). */
    @Test
    void given_a_tile_outside_the_grid_when_handled_then_it_is_a_404_problem_without_the_coordinates() {
        TileNotFoundException notFound = catchThrowableOfType(
                TileNotFoundException.class,
                () -> new HeatSupplyTileController(null, new PublicBaseUrl("https://myheatplan.example"))
                        .tile("3f9a1c0b72de", 14, 16399, 5373));

        ProblemDetail problem = handler.handleTileNotFound(notFound);

        assertThat(problem.getStatus()).isEqualTo(404);
        assertThat(problem.getDetail()).isNotBlank().doesNotContain("16399", "5373");
    }
}
