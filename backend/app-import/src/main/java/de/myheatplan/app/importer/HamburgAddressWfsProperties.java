package de.myheatplan.app.importer;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings of the Hamburg address WFS {@code HH_WFS_DOG} (DS-HH-05), used for the house coordinates and
 * the borough names; the defaults live in {@code application.yml}.
 *
 * @param baseUrl service endpoint
 * @param timeout timeout of each single request including the complete body
 * @param downloadDirectory directory for the temporary file that holds the feature response
 * @param batchSize largest number of addresses stored per batch
 */
@ConfigurationProperties("myheatplan.import.hamburg-addresses.wfs")
public record HamburgAddressWfsProperties(URI baseUrl, Duration timeout, Path downloadDirectory, int batchSize) {}
