package de.myheatplan.archfixtures.configuration.app.api;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Compliant: a Spring Boot application class, meta-annotated with @Configuration, in an
 * application module.
 */
@SpringBootApplication
public class CompliantApiSpringBootApplication {

    public static void main(String[] args) {
        // Never started; the fixture is only analysed by ArchUnit.
    }
}
