package de.myheatplan.app.importer;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings for the Berlin geothermal permission WFS (DS-BER-03); the defaults live in {@code
 * application.yml}.
 *
 * @param baseUrl service endpoint
 * @param pageSize number of areas requested per page
 * @param timeout timeout of each single request
 */
@ConfigurationProperties("myheatplan.import.berlin-geothermal-permission.wfs")
public record BerlinGeothermalPermissionWfsProperties(URI baseUrl, int pageSize, Duration timeout) {}
