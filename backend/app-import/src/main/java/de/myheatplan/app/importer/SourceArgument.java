package de.myheatplan.app.importer;

import java.util.Arrays;
import java.util.List;

/**
 * Parses the program argument {@code --source=<name>} that selects the one source an import run imports
 * (#51); it is checked before the Spring context starts (#57).
 */
public final class SourceArgument {

    /** Prefix of the program argument that names the source. */
    static final String SOURCE_OPTION = "--source=";

    private SourceArgument() {}

    /**
     * Returns the source name given as {@code --source=<name>}; other arguments are ignored.
     *
     * @throws IllegalArgumentException if the argument is missing, given more than once or names no known
     *     source; the message lists the known sources
     */
    public static String parse(String... args) {
        String sourceName = sourceNameOf(args);
        if (!ImportSourceNames.ALL.contains(sourceName)) {
            throw new IllegalArgumentException("Unknown source '" + sourceName + "'; " + knownSources());
        }
        return sourceName;
    }

    private static String sourceNameOf(String... args) {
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

    private static String knownSources() {
        return "known sources: " + String.join(", ", ImportSourceNames.ALL);
    }
}
