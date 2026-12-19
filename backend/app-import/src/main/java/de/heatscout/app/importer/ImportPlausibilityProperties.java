package de.heatscout.app.importer;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Plausibility settings of the import runs (#59); the defaults live in {@code application.yml}.
 *
 * @param maxAreaDropPercent largest acceptable drop in the number of areas against the active version in whole
 *     percent, by source name (see {@link ImportSourceNames})
 */
@ConfigurationProperties("heatscout.import")
public record ImportPlausibilityProperties(Map<String, Integer> maxAreaDropPercent) {}
