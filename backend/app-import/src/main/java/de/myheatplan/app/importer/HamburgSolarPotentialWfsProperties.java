package de.myheatplan.app.importer;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings of the Hamburg solar potential WFS (DS-HH-06); the defaults live in {@code application.yml}.
 *
 * @param baseUrl service endpoint
 * @param timeout timeout of each single request including the complete body
 * @param downloadDirectory directory for the temporary file that holds the feature response of one layer
 * @param batchSize largest number of buildings stored per batch
 */
@ConfigurationProperties("myheatplan.import.hamburg-solar-potential.wfs")
public record HamburgSolarPotentialWfsProperties(
        URI baseUrl, Duration timeout, Path downloadDirectory, int batchSize) {}
