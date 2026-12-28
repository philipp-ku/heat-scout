package de.myheatplan.adapters.search.web;

import de.myheatplan.adapters.shared.web.InvalidCityException;
import de.myheatplan.adapters.shared.web.InvalidLocationException;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Problem details of the API (RFC 9457, ADR-0013). Spring's standard exceptions, such as a wrong method (405), are
 * handled by the base class; unreadable JSON, an invalid location, a missing city and an invalid search query are a
 * 400, a tile that does not exist a 404 and anything else a 500 with a generic detail. Nothing from the request or from
 * exception messages is echoed or logged (NFR-001, NFR-002).
 */
@RestControllerAdvice
public class ApiProblemHandler extends ResponseEntityExceptionHandler {

    private static final Log LOG = LogFactory.getLog(ApiProblemHandler.class);

    /** Answers an invalid location with a 400 problem; the message of the exception contains no values. */
    @ExceptionHandler(InvalidLocationException.class)
    public ProblemDetail handleInvalidLocation(InvalidLocationException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    /** Answers an invalid city with a 400 problem; the message of the exception contains no values. */
    @ExceptionHandler(InvalidCityException.class)
    public ProblemDetail handleInvalidCity(InvalidCityException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    /** Answers an invalid search query with a 400 problem; the message of the exception contains no typed text. */
    @ExceptionHandler(InvalidSearchQueryException.class)
    public ProblemDetail handleInvalidSearchQuery(InvalidSearchQueryException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    /** Answers a tile that does not exist with a 404 problem; the message of the exception contains no coordinate. */
    @ExceptionHandler(TileNotFoundException.class)
    public ProblemDetail handleTileNotFound(TileNotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    /**
     * Answers an unreadable body with a 400 problem with a generic detail, because the message of the JSON parser may
     * quote the typed text.
     */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                status, "The request body is not readable JSON of the expected shape.");
        return handleExceptionInternal(exception, problem, headers, status, request);
    }

    /**
     * Answers any other exception with a 500 problem with a generic detail. Only the exception type is logged,
     * because messages of lower layers may contain request values.
     */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exception) {
        LOG.error("Unexpected " + exception.getClass().getName() + " while handling a request");
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
    }
}
