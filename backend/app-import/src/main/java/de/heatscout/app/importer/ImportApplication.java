package de.heatscout.app.importer;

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

    public static void main(String[] args) {
        System.exit(run(args));
    }

    /** Runs the import and returns the process exit code. */
    public static int run(String... args) {
        SpringApplication application = new SpringApplication(ImportApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        ConfigurableApplicationContext context = application.run(args);
        LOG.info("No import job is configured yet.");
        return SpringApplication.exit(context);
    }
}
