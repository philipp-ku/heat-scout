package de.myheatplan.archfixtures.testcoverage.other;

/**
 * Compliant itself (a test class), but in the wrong package for {@link
 * de.myheatplan.archfixtures.testcoverage.ViolatingClassWithTestInOtherPackage}, so it does not
 * count as that class's test.
 */
public class ViolatingClassWithTestInOtherPackageTest {}
