package de.myheatplan.app.importer;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings of the Hamburg WFS of the current heat supply (DS-HH-01); the defaults live in {@code
 * application.yml}.
 *
 * @param baseUrl service endpoint
 * @param timeout timeout of each single request including the complete body
 * @param downloadDirectory directory for the temporary file that holds the feature response
 */
@ConfigurationProperties("myheatplan.import.hamburg-heating-mix.wfs")
public record HamburgHeatingMixWfsProperties(URI baseUrl, Duration timeout, Path downloadDirectory) {}
