package de.myheatplan.archfixtures.testcoverage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Violating: a {@code @SpringBootApplication} class with a method besides {@code main} is not
 * covered by the context smoke test alone and needs a test class. No Spring test context scans this
 * fixture package, so this class is never started.
 */
@SpringBootApplication
public class ViolatingSpringBootApplicationWithOwnMethod {

    public static void main(String[] args) {
        SpringApplication.run(ViolatingSpringBootApplicationWithOwnMethod.class, args);
    }

    public static String greeting() {
        return "hello";
    }
}
