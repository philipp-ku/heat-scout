package de.myheatplan.adapters.shared.postgis;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Test support: applies the SQL files of the Liquibase master changelog to a PostGIS container through
 * plain JDBC, in changelog order. Liquibase itself is not used, so no {@code databasechangelog} table is
 * created; the formatted-SQL headers and {@code --rollback} lines are plain SQL comments. Not production
 * code.
 */
public final class PostgisSchema {

    private static final String CHANGELOG_DIRECTORY = "db/changelog/";
    private static final String MASTER_CHANGELOG = CHANGELOG_DIRECTORY + "db.changelog-master.yaml";
    private static final Pattern INCLUDED_FILE = Pattern.compile("(?m)^\\s*file:\\s*(\\S+)\\s*$");

    private PostgisSchema() {}

    /** Creates the MyHeatPlan schema in the given (running) container. */
    public static void apply(PostgreSQLContainer container) {
        try (Connection connection = DriverManager.getConnection(
                        container.getJdbcUrl(), container.getUsername(), container.getPassword());
                Statement statement = connection.createStatement()) {
            for (String file : includedFiles()) {
                statement.execute(load(CHANGELOG_DIRECTORY + file));
            }
        } catch (SQLException e) {
            throw new IllegalStateException("could not apply the schema", e);
        }
    }

    private static List<String> includedFiles() {
        List<String> files = new ArrayList<>();
        Matcher matcher = INCLUDED_FILE.matcher(load(MASTER_CHANGELOG));
        while (matcher.find()) {
            files.add(matcher.group(1));
        }
        if (files.isEmpty()) {
            throw new IllegalStateException("no file entries in " + MASTER_CHANGELOG);
        }
        return files;
    }

    private static String load(String resource) {
        try (InputStream in = PostgisSchema.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("missing classpath resource " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
