package de.myheatplan.architecture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.net.URISyntaxException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TestClassNamesTest {

    @TempDir
    Path emptyDirectory;

    @Test
    void givenMissingSystemProperty_whenLoading_thenFailsNamingTheProperty() {
        assertThatThrownBy(() -> TestClassNames.fromDirectories(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(TestClassNames.TEST_CLASS_DIRS_PROPERTY)
                .hasMessageContaining("is not set");
    }

    @Test
    void givenBlankSystemProperty_whenLoading_thenFailsNamingTheProperty() {
        assertThatThrownBy(() -> TestClassNames.fromDirectories(" "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(TestClassNames.TEST_CLASS_DIRS_PROPERTY)
                .hasMessageContaining("is not set");
    }

    @Test
    void givenListedDirectoryThatDoesNotExist_whenLoading_thenFailsNamingTheDirectory() {
        Path missing = emptyDirectory.resolve("does-not-exist");

        assertThatThrownBy(() -> TestClassNames.fromDirectories(emptyDirectory + File.pathSeparator + missing))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(missing.toString())
                .hasMessageContaining(TestClassNames.TEST_CLASS_DIRS_PROPERTY)
                .hasMessageContaining("does not exist");
    }

    @Test
    void givenSeveralExistingDirectories_whenLoading_thenReturnsTheNamesOfTheirClasses() throws URISyntaxException {
        Path ownTestClasses = ownTestClassDirectory();

        assertThat(TestClassNames.fromDirectories(emptyDirectory + File.pathSeparator + ownTestClasses))
                .contains(TestClassNamesTest.class.getName(), ArchitectureRulesTest.class.getName());
    }

    @Test
    void givenSystemPropertyWithExistingDirectory_whenLoadingFromSystemProperty_thenReturnsTheNamesOfItsClasses()
            throws URISyntaxException {
        Path ownTestClasses = ownTestClassDirectory();
        String previous = System.getProperty(TestClassNames.TEST_CLASS_DIRS_PROPERTY);
        System.setProperty(TestClassNames.TEST_CLASS_DIRS_PROPERTY, ownTestClasses.toString());
        try {
            assertThat(TestClassNames.fromSystemProperty()).contains(TestClassNamesTest.class.getName());
        } finally {
            restore(previous);
        }
    }

    private static Path ownTestClassDirectory() throws URISyntaxException {
        return Path.of(TestClassNamesTest.class
                .getProtectionDomain()
                .getCodeSource()
                .getLocation()
                .toURI());
    }

    private static void restore(String previous) {
        if (previous == null) {
            System.clearProperty(TestClassNames.TEST_CLASS_DIRS_PROPERTY);
        } else {
            System.setProperty(TestClassNames.TEST_CLASS_DIRS_PROPERTY, previous);
        }
    }
}
