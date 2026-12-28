package de.myheatplan.archfixtures.configuration.adapters.search;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Violates the rule "configuration classes only in application modules": @Configuration in an adapter. */
@Configuration
public class ViolatingConfigurationInAdapter {

    @Bean
    public String searchGreeting() {
        return "search";
    }
}
