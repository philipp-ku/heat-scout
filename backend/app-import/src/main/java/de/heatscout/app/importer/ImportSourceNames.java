package de.heatscout.app.importer;

import java.util.List;

/** Names of the sources an import run can import; they are the values of {@code --source=<name>} (#51, #57). */
public final class ImportSourceNames {

    /** Name of the Berlin source. */
    static final String BERLIN = "berlin";

    /** Name of the Hamburg source. */
    static final String HAMBURG = "hamburg";

    /** All known source names in ascending order. */
    public static final List<String> ALL = List.of(BERLIN, HAMBURG);

    private ImportSourceNames() {}
}
