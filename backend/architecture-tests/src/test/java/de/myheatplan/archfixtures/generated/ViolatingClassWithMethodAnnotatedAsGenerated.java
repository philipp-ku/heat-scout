package de.myheatplan.archfixtures.generated;

/** Violates the rule "no Generated annotations": one method is hidden from JaCoCo. */
public class ViolatingClassWithMethodAnnotatedAsGenerated {

    @FixtureGenerated
    public String hiddenFromCoverage() {
        return "hidden";
    }
}
