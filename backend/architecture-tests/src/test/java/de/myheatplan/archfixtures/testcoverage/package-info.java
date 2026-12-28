/**
 * Fixtures for the rule "every production class has a test class". Compliant: {@code package-info}
 * is never reported. The annotation makes the compiler emit a {@code package-info.class}, so the
 * rule really sees this class.
 */
@NullMarked
package de.myheatplan.archfixtures.testcoverage;

import org.jspecify.annotations.NullMarked;
