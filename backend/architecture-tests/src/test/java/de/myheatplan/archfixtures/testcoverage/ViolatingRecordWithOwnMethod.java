package de.myheatplan.archfixtures.testcoverage;

/** Violating: a record with a hand-written method needs a test class. */
public record ViolatingRecordWithOwnMethod(String name) {

    public boolean isBlank() {
        return name.isBlank();
    }
}
