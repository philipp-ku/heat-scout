package de.heatscout.app.importer;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings of the Hamburg solar potential WFS (DS-HH-06); the defaults live in {@code application.yml}.
 *
 * <p>STUB for #159: not enabled and without defaults yet.
 *
 * @param baseUrl service endpoint
 * @param timeout timeout of each single request including the complete body
 * @param downloadDirectory directory for the temporary file that holds the feature response
 * @param batchSize largest number of buildings stored per batch
 */
@ConfigurationProperties("heatscout.import.hamburg-solar-potential.wfs")
public record HamburgSolarPotentialWfsProperties(
        URI baseUrl, Duration timeout, Path downloadDirectory, int batchSize) {}
