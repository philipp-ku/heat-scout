package de.heatscout.app.importer;

import de.heatscout.usecases.importing.ImportFailedException;
import de.heatscout.usecases.importing.ImportHeatSupplyAreas;
import de.heatscout.usecases.importing.ImportSummary;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Entry point of the import process: imports the one source selected by {@code --source=<name>} without a
 * web server and exits (ADR-0008, #51).
 */
@SpringBootApplication
public class ImportApplication {

    private static final Logger LOG = LoggerFactory.getLogger(ImportApplication.class);
    private static final int EXIT_SUCCESS = 0;
    private static final int EXIT_IMPORT_FAILED = 1;
    private static final int EXIT_USAGE_ERROR = 2;

    public static void main(String[] args) {
        System.exit(run(args));
    }

    /**
     * Runs the import of the selected source and returns the process exit code: 0 on success, 1 if the
     * import failed, 2 if the source argument is missing, repeated or unknown. The source argument is checked
     * before the Spring context starts (#57).
     */
    public static int run(String... args) {
        return parseSourceName(args)
                .map(sourceName -> runInContext(sourceName, args))
                .orElse(EXIT_USAGE_ERROR);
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
