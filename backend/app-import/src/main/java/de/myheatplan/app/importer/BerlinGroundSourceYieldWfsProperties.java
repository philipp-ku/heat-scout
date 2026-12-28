package de.myheatplan.app.importer;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings for the Berlin geothermal potential WFS (DS-BER-05); the defaults live in {@code
 * application.yml}.
 *
 * @param baseUrl service endpoint
 * @param pageSize number of areas requested per page
 * @param timeout timeout of each single request
 */
@ConfigurationProperties("myheatplan.import.berlin-ground-source-yield.wfs")
public record BerlinGroundSourceYieldWfsProperties(URI baseUrl, int pageSize, Duration timeout) {}
