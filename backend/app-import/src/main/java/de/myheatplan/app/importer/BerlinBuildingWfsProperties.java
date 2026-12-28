package de.myheatplan.app.importer;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings for the building layers of the Berlin heat planning WFS (DS-BER-01); the defaults live in {@code
 * application.yml}.
 *
 * @param baseUrl service endpoint
 * @param pageSize number of blocks requested per page
 * @param timeout timeout of each single request
 */
@ConfigurationProperties("myheatplan.import.berlin-buildings.wfs")
public record BerlinBuildingWfsProperties(URI baseUrl, int pageSize, Duration timeout) {}
