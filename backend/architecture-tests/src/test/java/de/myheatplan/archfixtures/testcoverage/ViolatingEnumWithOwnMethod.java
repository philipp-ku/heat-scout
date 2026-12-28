package de.myheatplan.archfixtures.testcoverage;

/** Violating: an enum with a hand-written method needs a test class. */
public enum ViolatingEnumWithOwnMethod {
    FIRST,
    SECOND;

    public boolean isFirst() {
        return this == FIRST;
    }
}
