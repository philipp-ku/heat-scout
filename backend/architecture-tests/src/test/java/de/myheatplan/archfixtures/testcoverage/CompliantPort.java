package de.myheatplan.archfixtures.testcoverage;

/**
 * Compliant: an interface without default or static methods (a port) is tested through its
 * implementations.
 */
public interface CompliantPort {

    String find(String key);
}
