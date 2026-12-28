package de.myheatplan.archfixtures.testcoverage;

/**
 * Compliant: {@link CompliantClassWithNestedClassesTest} exists. Its nested, inner, anonymous and
 * local classes have no test classes of their own and are not reported, because only top-level
 * classes are checked.
 */
public class CompliantClassWithNestedClasses {

    /** Nested class, tested through the enclosing class. */
    public static class Builder {

        public CompliantClassWithNestedClasses build() {
            return new CompliantClassWithNestedClasses();
        }
    }

    /** Inner class, tested through the enclosing class. */
    public class Inner {}

    public Runnable anonymous() {
        return new Runnable() {
            @Override
            public void run() {}
        };
    }

    public Object local() {
        class Local {}
        return new Local();
    }
}
