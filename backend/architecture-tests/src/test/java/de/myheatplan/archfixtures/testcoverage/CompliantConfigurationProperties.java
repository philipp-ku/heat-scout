package de.myheatplan.archfixtures.testcoverage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Compliant: a {@code @ConfigurationProperties} record without methods of its own needs no test
 * class; the context test of the application that loads it covers it.
 */
@ConfigurationProperties(prefix = "myheatplan.fixture")
public record CompliantConfigurationProperties(String baseUrl, int timeoutSeconds) {}
