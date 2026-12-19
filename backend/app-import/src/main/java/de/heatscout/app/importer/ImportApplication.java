package de.heatscout.app.importer;

import de.heatscout.usecases.importing.ImportFailedException;
import de.heatscout.usecases.importing.ImportHeatSupplyAreas;
import de.heatscout.usecases.importing.ImportSummary;
import java.util.Arrays;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Entry point of the import process: imports the one source selected by {@code --source=<name>} without a
 * web server and exits (ADR-0008, #51). With {@code --list-sources} it prints the known source names one per
 * line on stdout and exits without starting the Spring context (#60).
 */
@SpringBootApplication
public class ImportApplication {

    private static final Logger LOG = LoggerFactory.getLogger(ImportApplication.class);
    private static final int EXIT_SUCCESS = 0;
    private static final int EXIT_IMPORT_FAILED = 1;
    private static final int EXIT_USAGE_ERROR = 2;
    private static final String LIST_SOURCES_OPTION = "--list-sources";

    public static void main(String[] args) {
        System.exit(run(args));
    }

    /**
     * Runs the import of the selected source and returns the process exit code: 0 on success, 1 if the
     * import failed, 2 if the source argument is missing, repeated or unknown. The source argument is checked
     * before the Spring context starts (#57). With {@code --list-sources} it only prints the known source
     * names and returns 0, or 2 if a source argument is given as well (#60).
     */
    public static int run(String... args) {
        if (Arrays.asList(args).contains(LIST_SOURCES_OPTION)) {
            return listSources(args);
        }
        return parseSourceName(args)
                .map(sourceName -> runInContext(sourceName, args))
                .orElse(EXIT_USAGE_ERROR);
    }

    private static int listSources(String... args) {
        if (Arrays.stream(args).anyMatch(arg -> arg.startsWith(SourceArgument.SOURCE_OPTION))) {
            LOG.error(
                    "Usage error: {} cannot be combined with {}<name>",
                    LIST_SOURCES_OPTION,
                    SourceArgument.SOURCE_OPTION);
            return EXIT_USAGE_ERROR;
        }
        ImportSourceNames.ALL.forEach(System.out::println);
        return EXIT_SUCCESS;
    }

    private static Optional<String> parseSourceName(String... args) {
        try {
            return Optional.of(SourceArgument.parse(args));
        } catch (IllegalArgumentException e) {
            LOG.error("Usage error: {}", e.getMessage());
            return Optional.empty();
        }
    }

    private static int runInContext(String sourceName, String... args) {
        SpringApplication application = new SpringApplication(ImportApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        ConfigurableApplicationContext context = application.run(args);
        int exitCode = runImport(context.getBean(ImportSourceSelection.class).select(sourceName));
        return SpringApplication.exit(context, () -> exitCode);
    }

    private static int runImport(ImportHeatSupplyAreas importHeatSupplyAreas) {
        try {
            ImportSummary summary = importHeatSupplyAreas.run();
            LOG.info(summary.toLogText());
            summary.cleanupFailure()
                    .ifPresent(failure ->
                            LOG.warn("Import succeeded, but cleanup of old data versions failed: {}", failure));
            return EXIT_SUCCESS;
        } catch (ImportFailedException e) {
            LOG.error("Import failed: {}", e.getMessage(), e);
            return EXIT_IMPORT_FAILED;
        }
    }
}
