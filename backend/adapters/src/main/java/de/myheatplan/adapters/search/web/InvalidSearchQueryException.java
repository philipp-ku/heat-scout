package de.myheatplan.adapters.search.web;

/** The query of an address search request is invalid; the message never contains the typed text. */
public class InvalidSearchQueryException extends RuntimeException {

    public InvalidSearchQueryException(String message) {
        super(message);
    }
}
