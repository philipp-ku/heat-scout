package de.myheatplan.adapters.shared.web;

/** The location of a lookup request is not a valid GeoJSON point; the message never contains the values. */
public class InvalidLocationException extends RuntimeException {

    public InvalidLocationException(String message) {
        super(message);
    }
}
