package de.myheatplan.app.importer;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Rules for the import of the Hamburg heating mix (DS-HH-01); the defaults live in {@code application.yml}.
 *
 * @param shareSumTolerance how far the sum of the shares of an area may be from 100, in percentage points (0 to 5)
 */
@ConfigurationProperties("myheatplan.import.hamburg-heating-mix")
public record HamburgHeatingMixProperties(double shareSumTolerance) {}
