package de.myheatplan.archfixtures.generated;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Stands in for annotations such as {@code lombok.Generated} or {@code javax.annotation.processing
 * .Generated}: JaCoCo hides every element annotated with an annotation whose simple name contains
 * {@code Generated} (CLASS or RUNTIME retention) from the coverage report.
 */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR, ElementType.FIELD})
public @interface FixtureGenerated {}
