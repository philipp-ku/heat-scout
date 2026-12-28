package de.myheatplan.archfixtures.testcoverage;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Violating: a {@code @Configuration} class with a public method that is not a {@code @Bean}
 * method is not pure wiring, so it needs a test class.
 */
@Configuration
public class ViolatingConfigurationWithNonBeanMethod {

    @Bean
    public String greeting() {
        return normalise(" hello ");
    }

    public String normalise(String value) {
        return value.strip();
    }
}
