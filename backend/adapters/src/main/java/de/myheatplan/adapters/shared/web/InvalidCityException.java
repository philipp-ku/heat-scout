package de.myheatplan.adapters.shared.web;

/** The city of a lookup request is missing; the message never contains values of the request. */
public class InvalidCityException extends RuntimeException {

    public InvalidCityException(String message) {
        super(message);
    }
}
