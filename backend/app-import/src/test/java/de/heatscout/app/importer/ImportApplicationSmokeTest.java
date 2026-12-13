package de.heatscout.app.importer;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.util.ClassUtils;

/**
 * Smoke test of the import process (ADR-0008): it starts without a web server and exits with code
 * 0. {@code main} is expected to call {@code System.exit(run(args))}, so the test calls {@code run}
 * directly instead of terminating the test JVM.
 */
class ImportApplicationSmokeTest {

    @Test
    void givenImportProcess_whenRunWithoutArguments_thenExitCodeIsZero() {
        int exitCode = ImportApplication.run();

        assertThat(exitCode).isZero();
    }

    @Test
    void givenImportClasspath_whenCheckingForAWebStack_thenNoServletOrReactiveWebServerIsPresent() {
        ClassLoader classLoader = ImportApplication.class.getClassLoader();

        assertThat(ClassUtils.isPresent("org.springframework.web.servlet.DispatcherServlet", classLoader))
                .as("Spring MVC on the classpath")
                .isFalse();
        assertThat(ClassUtils.isPresent("org.springframework.web.reactive.DispatcherHandler", classLoader))
                .as("Spring WebFlux on the classpath")
                .isFalse();
        assertThat(ClassUtils.isPresent("jakarta.servlet.Servlet", classLoader))
                .as("Servlet API on the classpath")
                .isFalse();
    }
}
