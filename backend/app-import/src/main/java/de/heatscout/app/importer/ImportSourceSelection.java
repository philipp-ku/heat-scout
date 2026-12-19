package de.heatscout.app.importer;

import de.heatscout.usecases.importing.ImportHeatSupplyAreas;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Selects the import of the one source an import run imports by its name (#51, #57); runs of different
 * sources can run in parallel as separate processes.
 */
public final class ImportSourceSelection {

    private final SortedMap<String, ImportHeatSupplyAreas> importsBySource;

    /**
     * Creates the selection.
     *
     * @param importsBySource the import of each source by its name; must not be empty
     */
    public ImportSourceSelection(Map<String, ImportHeatSupplyAreas> importsBySource) {
        Objects.requireNonNull(importsBySource, "importsBySource must not be null");
        if (importsBySource.isEmpty()) {
            throw new IllegalArgumentException("importsBySource must not be empty");
        }
        this.importsBySource = Collections.unmodifiableSortedMap(new TreeMap<>(importsBySource));
    }

    /** Returns the names of the known sources in ascending order. */
    public List<String> sourceNames() {
        return List.copyOf(importsBySource.keySet());
    }

    /**
     * Selects the import of the given source name, as parsed by {@link SourceArgument}.
     *
     * @throws IllegalArgumentException if the name is no known source; the message lists the known sources
     */
    public ImportHeatSupplyAreas select(String sourceName) {
        ImportHeatSupplyAreas selected = importsBySource.get(sourceName);
        if (selected == null) {
            throw new IllegalArgumentException("Unknown source '" + sourceName + "'; " + knownSources());
        }
        return selected;
    }

    private String knownSources() {
        return "known sources: " + String.join(", ", importsBySource.keySet());
    }
}
