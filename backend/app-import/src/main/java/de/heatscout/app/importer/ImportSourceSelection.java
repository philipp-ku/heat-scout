package de.heatscout.app.importer;

import de.heatscout.usecases.importing.ImportHeatSupplyAreas;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Selects the one source an import run imports from the program argument {@code --source=<name>} (#51);
 * runs of different sources can run in parallel as separate processes.
 */
public final class ImportSourceSelection {

    private static final String SOURCE_OPTION = "--source=";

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
     * Selects the import named by the program argument {@code --source=<name>}; other arguments are ignored.
     *
     * @throws IllegalArgumentException if the argument is missing, given more than once or names no known
     *     source; the message lists the known sources
     */
    public ImportHeatSupplyAreas select(String... args) {
        String sourceName = sourceNameOf(args);
        ImportHeatSupplyAreas selected = importsBySource.get(sourceName);
        if (selected == null) {
            throw new IllegalArgumentException("Unknown source '" + sourceName + "'; " + knownSources());
        }
        return selected;
    }

    private String sourceNameOf(String... args) {
        List<String> sourceNames = Arrays.stream(args)
                .filter(arg -> arg.startsWith(SOURCE_OPTION))
                .map(arg -> arg.substring(SOURCE_OPTION.length()))
                .toList();
        if (sourceNames.size() != 1) {
            throw new IllegalArgumentException(
                    "Give the source to import exactly once as " + SOURCE_OPTION + "<name>; " + knownSources());
        }
        return sourceNames.getFirst();
    }

    private String knownSources() {
        return "known sources: " + String.join(", ", importsBySource.keySet());
    }
}
