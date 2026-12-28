package de.myheatplan.archfixtures.testcoverage;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Compliant: a pure {@code @Configuration} class with only a constructor and {@code @Bean}
 * methods needs no test class; the context test of its application covers it.
 */
@Configuration
public class CompliantSpringConfiguration {

    private final String greeting;

    public CompliantSpringConfiguration() {
        this.greeting = "hello";
    }

    @Bean
    public String greeting() {
        return greeting;
    }
}
