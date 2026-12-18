package de.heatscout.app.importer;

import de.heatscout.usecases.importing.ImportFailedException;
import de.heatscout.usecases.importing.ImportHeatSupplyAreas;
import de.heatscout.usecases.importing.ImportSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;

/** Entry point of the import process: runs an import without a web server and exits (ADR-0008). */
@SpringBootApplication
public class ImportApplication {

    private static final Logger LOG = LoggerFactory.getLogger(ImportApplication.class);
    private static final int EXIT_SUCCESS = 0;
    private static final int EXIT_IMPORT_FAILED = 1;

    public static void main(String[] args) {
        System.exit(run(args));
    }

    /** Runs the import and returns the process exit code: 0 on success, 1 if the import failed. */
    public static int run(String... args) {
        SpringApplication application = new SpringApplication(ImportApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        ConfigurableApplicationContext context = application.run(args);
        int exitCode = runImport(context.getBean(ImportHeatSupplyAreas.class));
        return SpringApplication.exit(context, () -> exitCode);
    }

    private static int runImport(ImportHeatSupplyAreas importHeatSupplyAreas) {
        try {
            ImportSummary summary = importHeatSupplyAreas.run();
            LOG.info(summary.toLogText());
            return EXIT_SUCCESS;
        } catch (ImportFailedException e) {
            LOG.error("Import failed: {}", e.getMessage(), e);
            return EXIT_IMPORT_FAILED;
        }
    }
}
