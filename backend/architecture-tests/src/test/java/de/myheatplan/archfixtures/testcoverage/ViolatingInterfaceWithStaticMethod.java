package de.myheatplan.archfixtures.testcoverage;

/** Violating: an interface with a static method contains logic, so it needs a test class. */
public interface ViolatingInterfaceWithStaticMethod {

    String find(String key);

    static String normalise(String key) {
        return key.strip();
    }
}
