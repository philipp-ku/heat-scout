package de.heatscout.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;

/**
 * Problem details of the search API (#72, ADR-0013, RFC 9457): an invalid location is a 400, anything unexpected a
 * 500 with a generic detail; nothing from the request or the exception message is echoed (NFR-001, NFR-002).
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
}
