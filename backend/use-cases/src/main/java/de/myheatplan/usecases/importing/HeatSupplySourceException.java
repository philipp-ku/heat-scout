package de.myheatplan.usecases.importing;

/** Thrown when a heat supply source cannot be read completely; no partial result is delivered. */
public final class HeatSupplySourceException extends RuntimeException {

    public HeatSupplySourceException(String message) {
        super(message);
    }

    public HeatSupplySourceException(String message, Throwable cause) {
        super(message, cause);
    }
}
