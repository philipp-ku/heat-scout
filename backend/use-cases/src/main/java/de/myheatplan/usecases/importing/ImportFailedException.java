package de.myheatplan.usecases.importing;

/** Thrown when an import run fails; the previously active data version stays active. */
public final class ImportFailedException extends RuntimeException {

    public ImportFailedException(String message) {
        super(message);
    }

    public ImportFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
