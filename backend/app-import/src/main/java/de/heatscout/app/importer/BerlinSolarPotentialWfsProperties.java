package de.heatscout.app.importer;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings of the Berlin solar potential WFS (DS-BER-04); the defaults live in {@code application.yml}.
 *
 * <p>STUB for #146: not enabled by any configuration yet.
 *
 * @param baseUrl service endpoint
 * @param pageSize number of buildings requested per page
 * @param timeout timeout of each single request
 */
@ConfigurationProperties("heatscout.import.berlin-solar-potential.wfs")
public record BerlinSolarPotentialWfsProperties(URI baseUrl, int pageSize, Duration timeout) {}
