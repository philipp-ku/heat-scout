package de.myheatplan.archfixtures.testcoverage;

/**
 * Compliant: an exception class whose constructors only pass their arguments to {@code super}
 * needs no test class.
 */
public class CompliantFixtureException extends RuntimeException {

    public CompliantFixtureException(String message) {
        super(message);
    }

    public CompliantFixtureException(String message, Throwable cause) {
        super(message, cause);
    }
}
