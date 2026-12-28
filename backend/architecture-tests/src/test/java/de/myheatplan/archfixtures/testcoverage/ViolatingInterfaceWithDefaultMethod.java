package de.myheatplan.archfixtures.testcoverage;

/** Violating: an interface with a default method contains logic, so it needs a test class. */
public interface ViolatingInterfaceWithDefaultMethod {

    String find(String key);

    default String findOrEmpty(String key) {
        String value = find(key);
        return value == null ? "" : value;
    }
}
