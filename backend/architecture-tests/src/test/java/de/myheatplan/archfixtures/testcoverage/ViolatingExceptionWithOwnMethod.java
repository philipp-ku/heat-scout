package de.myheatplan.archfixtures.testcoverage;

/**
 * Violating: an exception class with a method of its own besides its constructors contains
 * logic, so it needs a test class.
 */
public class ViolatingExceptionWithOwnMethod extends RuntimeException {

    private final String key;

    public ViolatingExceptionWithOwnMethod(String key) {
        super("Unknown key: " + key);
        this.key = key;
    }

    public String describe() {
        return "Lookup failed for " + key.strip();
    }
}
