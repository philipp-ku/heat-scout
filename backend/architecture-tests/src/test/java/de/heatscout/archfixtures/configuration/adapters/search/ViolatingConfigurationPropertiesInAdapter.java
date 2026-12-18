package de.heatscout.archfixtures.configuration.adapters.search;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Violates the rule "configuration classes only in application modules": @ConfigurationProperties
 * in an adapter.
 */
@ConfigurationProperties(prefix = "heatscout.fixture.search")
public record ViolatingConfigurationPropertiesInAdapter(String baseUrl) {}
