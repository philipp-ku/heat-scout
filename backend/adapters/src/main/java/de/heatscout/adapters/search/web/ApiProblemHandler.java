package de.heatscout.adapters.search.web;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Problem details of the API (RFC 9457, ADR-0013). Spring's standard exceptions, such as unreadable JSON (400) or a
 * wrong method (405), are handled by the base class; an invalid location is a 400 and anything else a 500 with a
 * generic detail. Nothing from the request or from exception messages is echoed or logged (NFR-001, NFR-002).
 */
@RestControllerAdvice
public class ApiProblemHandler extends ResponseEntityExceptionHandler {

    private static final Log LOG = LogFactory.getLog(ApiProblemHandler.class);

    /** Answers an invalid location with a 400 problem; the message of the exception contains no values. */
    @ExceptionHandler(InvalidLocationException.class)
    public ProblemDetail handleInvalidLocation(InvalidLocationException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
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
