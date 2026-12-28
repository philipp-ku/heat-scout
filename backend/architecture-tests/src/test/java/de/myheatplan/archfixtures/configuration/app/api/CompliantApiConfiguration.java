package de.myheatplan.archfixtures.configuration.app.api;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Compliant: @Configuration belongs into an application module. */
@Configuration
public class CompliantApiConfiguration {

    @Bean
    public String apiGreeting() {
        return "api";
    }
}
