package de.heatscout.app.importer;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** STUB of #113 so that the tests compile; no configuration registers it and application.yml has no values yet. */
@ConfigurationProperties("heatscout.import.berlin-geothermal-permission.wfs")
public record BerlinGeothermalPermissionWfsProperties(URI baseUrl, int pageSize, Duration timeout) {}
