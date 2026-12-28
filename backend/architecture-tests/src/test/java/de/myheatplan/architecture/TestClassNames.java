package de.myheatplan.architecture;

import static java.util.stream.Collectors.toUnmodifiableSet;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Test support: loads the fully qualified names of the compiled test classes of the production
 * modules. The architecture-tests build passes their test class directories in the system property
 * {@value #TEST_CLASS_DIRS_PROPERTY}, separated by the platform path separator.
 */
final class TestClassNames {

    static final String TEST_CLASS_DIRS_PROPERTY = "myheatplan.testClassDirs";

    private TestClassNames() {}

    /** Loads the test class names from the directories listed in {@value #TEST_CLASS_DIRS_PROPERTY}. */
    static Set<String> fromSystemProperty() {
        return fromDirectories(System.getProperty(TEST_CLASS_DIRS_PROPERTY));
    }

    /**
     * Loads the names of all classes in the given directories.
     *
     * @param directories directories separated by {@link File#pathSeparator}; {@code null} or blank
     *     if the system property is missing
     * @throws IllegalStateException if no directory is given or a listed directory does not exist
     */
    static Set<String> fromDirectories(String directories) {
        if (directories == null || directories.isBlank()) {
            throw new IllegalStateException("System property " + TEST_CLASS_DIRS_PROPERTY
                    + " is not set; the architecture-tests build must pass the test class directories"
                    + " of the production modules");
        }
        List<Path> paths =
                Stream.of(directories.split(File.pathSeparator)).map(Path::of).toList();
        paths.forEach(TestClassNames::requireDirectory);
        return new ClassFileImporter()
                .importPaths(paths).stream().map(JavaClass::getName).collect(toUnmodifiableSet());
    }

    private static void requireDirectory(Path path) {
        if (!Files.isDirectory(path)) {
            throw new IllegalStateException("Test class directory " + path + " listed in system property "
                    + TEST_CLASS_DIRS_PROPERTY + " does not exist");
        }
    }
}
