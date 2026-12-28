package de.myheatplan.app.importer;

import de.myheatplan.usecases.importing.MaxAreaDrop;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Plausibility settings of the import runs (#59); the defaults live in {@code application.yml}.
 *
 * @param maxAreaDropPercent largest acceptable drop in the number of areas against the active version in whole
 *     percent, by source name (see {@link ImportSourceNames})
 */
@ConfigurationProperties("myheatplan.import")
public record ImportPlausibilityProperties(Map<String, Integer> maxAreaDropPercent) {

    /**
     * Returns the largest acceptable drop in areas of the given source.
     *
     * @throws IllegalStateException if no value is configured for the source
     * @throws IllegalArgumentException if the configured value is outside 0–100
     */
    public MaxAreaDrop maxAreaDropFor(String sourceName) {
        Integer percent = maxAreaDropPercent == null ? null : maxAreaDropPercent.get(sourceName);
        if (percent == null) {
            throw new IllegalStateException("myheatplan.import.max-area-drop-percent." + sourceName + " must be set");
        }
        return new MaxAreaDrop(percent);
    }
}
