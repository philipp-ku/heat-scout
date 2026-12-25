package de.heatscout.app.importer;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** STUB of #110: not registered and without defaults in {@code application.yml}, so that the tests compile. */
@ConfigurationProperties("heatscout.import.hamburg-heating-mix.wfs")
public record HamburgHeatingMixWfsProperties(URI baseUrl, Duration timeout, Path downloadDirectory) {}
