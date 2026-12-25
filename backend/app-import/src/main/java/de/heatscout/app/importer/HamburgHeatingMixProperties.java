package de.heatscout.app.importer;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** STUB of #110: not registered and without default in {@code application.yml}, so that the tests compile. */
@ConfigurationProperties("heatscout.import.hamburg-heating-mix")
public record HamburgHeatingMixProperties(double shareSumTolerance) {}
