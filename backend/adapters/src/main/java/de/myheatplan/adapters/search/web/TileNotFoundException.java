package de.myheatplan.adapters.search.web;

/** There is no heat supply tile at the requested coordinate; the message never contains the coordinate. */
public class TileNotFoundException extends RuntimeException {

    public TileNotFoundException(String message) {
        super(message);
    }
}
