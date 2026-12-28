package de.myheatplan.adapters.importing;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test support: reads the license and attribution of one source from {@code docs/data-sources.md}, so
 * that the source descriptions in code can be compared with the documentation (#52). The path is
 * relative to the Gradle module directory, which is the working directory of the test task. Not
 * production code.
 */
public final class DataSourcesDocument {

    /** {@code docs/data-sources.md}, seen from {@code backend/<module>}. */
    public static final Path DEFAULT_PATH = Path.of("..", "..", "docs", "data-sources.md");

    /** License cell: "name (id), &lt;url&gt;", optionally followed by a note in parentheses, e.g. its origin. */
    private static final Pattern LICENSE_CELL =
            Pattern.compile("^(.+?) \\(([^()]+)\\), <(https?://[^>]+)>(?: \\([^()]*\\))?$");

    /** Start of an attribution cell whose quoted text must be stored: demanded by the license or credited voluntarily. */
    private static final List<String> ATTRIBUTION_MARKERS = List.of("**Required:**", "**Voluntary:**");

    private static final Pattern QUOTED_TEXT = Pattern.compile("\"([^\"]+)\"");

    private final List<String> lines;

    private DataSourcesDocument(List<String> lines) {
        this.lines = lines;
    }

    /** Reads {@code docs/data-sources.md} from {@link #DEFAULT_PATH}. */
    public static DataSourcesDocument read() {
        try {
            return new DataSourcesDocument(Files.readAllLines(DEFAULT_PATH, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + DEFAULT_PATH.toAbsolutePath(), e);
        }
    }

    /** The documented entry of the source with the given id, e.g. {@code DS-BER-01}. */
    public Entry entry(String sourceId) {
        List<String> section = section(sourceId);
        String license = cell(section, "License", sourceId);
        Matcher matcher = LICENSE_CELL.matcher(license);
        if (!matcher.matches()) {
            throw new IllegalStateException(
                    "License row of " + sourceId + " is not 'name (id), <url>' but '" + license + "'");
        }
        return new Entry(
                matcher.group(2),
                matcher.group(1),
                URI.create(matcher.group(3)),
                attribution(cell(section, "Attribution text", sourceId), sourceId));
    }

    private List<String> section(String sourceId) {
        String heading = "## " + sourceId + ":";
        int start = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith(heading)) {
                start = i + 1;
                break;
            }
        }
        if (start < 0) {
            throw new IllegalStateException("no section '" + heading + "' in " + DEFAULT_PATH);
        }
        int end = start;
        while (end < lines.size() && !lines.get(end).startsWith("## ")) {
            end++;
        }
        return lines.subList(start, end);
    }

    private static String cell(List<String> section, String field, String sourceId) {
        String prefix = "| " + field + " | ";
        return section.stream()
                .filter(line -> line.startsWith(prefix))
                .map(line ->
                        line.substring(prefix.length(), line.lastIndexOf('|')).trim())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no row '" + field + "' in section " + sourceId));
    }

    private static Optional<String> attribution(String cell, String sourceId) {
        if (ATTRIBUTION_MARKERS.stream().noneMatch(cell::startsWith)) {
            return Optional.empty();
        }
        Matcher quoted = QUOTED_TEXT.matcher(cell);
        if (!quoted.find()) {
            throw new IllegalStateException("attribution of " + sourceId + " has no quoted text");
        }
        return Optional.of(quoted.group(1));
    }

    /**
     * License and attribution of one source as documented.
     *
     * @param attributionText the quoted text if the docs mark the attribution as required or voluntary, else empty
     */
    public record Entry(String licenseId, String licenseName, URI licenseUrl, Optional<String> attributionText) {}
}
