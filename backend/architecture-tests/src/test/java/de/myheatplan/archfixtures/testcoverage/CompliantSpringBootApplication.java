package de.myheatplan.archfixtures.testcoverage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Compliant: a {@code @SpringBootApplication} class with only {@code main} needs no test class;
 * the context smoke test of its module covers it. No Spring test context scans this fixture
 * package, so this class is never started.
 */
@SpringBootApplication
public class CompliantSpringBootApplication {

    public static void main(String[] args) {
        SpringApplication.run(CompliantSpringBootApplication.class, args);
    }
}
