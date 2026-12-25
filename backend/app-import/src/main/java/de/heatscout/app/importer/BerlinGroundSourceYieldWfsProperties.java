package de.heatscout.app.importer;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** STUB (#144): not registered and without defaults in {@code application.yml}, so that the tests compile. */
@ConfigurationProperties("heatscout.import.berlin-ground-source-yield.wfs")
public record BerlinGroundSourceYieldWfsProperties(URI baseUrl, int pageSize, Duration timeout) {}
