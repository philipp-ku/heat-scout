package de.heatscout.app.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.heatscout.usecases.importing.DataVersionMetadata;
import de.heatscout.usecases.importing.HeatSupplyAreaStore;
import de.heatscout.usecases.importing.ImportHeatSupplyAreas;
import de.heatscout.usecases.importing.ImportedArea;
import de.heatscout.usecases.importing.License;
import de.heatscout.usecases.importing.SourceDescription;
import de.heatscout.usecases.importing.SourceLock;
import de.heatscout.usecases.importing.SourceReadResult;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Unit test of the selection of the one source an import run imports (#51, decision 1): the program
 * argument {@code --source=<name>} selects exactly one import; a missing, unknown or repeated argument is a
 * usage error whose message lists the known sources.
 */
class ImportSourceSelectionTest {

    private static final String DATASOURCE_URL = "--spring.datasource.url=jdbc:postgresql://localhost/heatscout";

    private final ImportHeatSupplyAreas berlinImport = importOf("DS-BER-01");
    private final ImportHeatSupplyAreas hamburgImport = importOf("DS-HH-04");
    private final ImportSourceSelection selection =
            new ImportSourceSelection(Map.of("berlin", berlinImport, "hamburg", hamburgImport));

    // --- select: one source per run ---

    @Test
    void given_source_hamburg_when_selecting_then_the_hamburg_import_is_returned() {
        assertThat(selection.select("--source=hamburg")).isSameAs(hamburgImport);
    }

    @Test
    void given_source_berlin_when_selecting_then_the_berlin_import_is_returned() {
        assertThat(selection.select("--source=berlin")).isSameAs(berlinImport);
    }

    @Test
    void given_the_source_between_other_program_arguments_when_selecting_then_the_other_arguments_are_ignored() {
        assertThat(selection.select(DATASOURCE_URL, "--source=hamburg", "--spring.datasource.username=import"))
                .isSameAs(hamburgImport);
    }

    // --- select: usage errors (exit code 2) ---

    @Test
    void given_no_source_argument_when_selecting_then_it_fails_with_a_message_listing_the_known_sources() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> selection.select(DATASOURCE_URL))
                .withMessageContaining("--source")
                .withMessageContaining("berlin, hamburg");
    }

    @Test
    void given_no_arguments_at_all_when_selecting_then_it_fails_with_a_message_listing_the_known_sources() {
        assertThatIllegalArgumentException()
                .isThrownBy(selection::select)
                .withMessageContaining("--source")
                .withMessageContaining("berlin, hamburg");
    }

    @Test
    void given_an_unknown_source_when_selecting_then_it_fails_with_a_message_naming_it_and_listing_the_known_sources() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> selection.select("--source=bremen"))
                .withMessageContaining("bremen")
                .withMessageContaining("berlin, hamburg");
    }

    @Test
    void given_an_empty_source_name_when_selecting_then_it_fails_with_a_message_listing_the_known_sources() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> selection.select("--source="))
                .withMessageContaining("berlin, hamburg");
    }

    @Test
    void given_two_different_sources_when_selecting_then_it_fails_with_a_message_listing_the_known_sources() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> selection.select("--source=berlin", "--source=hamburg"))
                .withMessageContaining("--source")
                .withMessageContaining("berlin, hamburg");
    }

    @Test
    void given_the_same_source_twice_when_selecting_then_it_fails_as_the_argument_is_given_more_than_once() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> selection.select("--source=hamburg", "--source=hamburg"))
                .withMessageContaining("--source")
                .withMessageContaining("berlin, hamburg");
    }

    // --- sourceNames ---

    @Test
    void given_imports_in_any_order_when_asking_for_the_source_names_then_they_are_sorted_ascending() {
        Map<String, ImportHeatSupplyAreas> imports = new LinkedHashMap<>();
        imports.put("hamburg", hamburgImport);
        imports.put("berlin", berlinImport);

        assertThat(new ImportSourceSelection(imports).sourceNames()).containsExactly("berlin", "hamburg");
    }

    // --- constructor ---

    @Test
    void given_a_null_map_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new ImportSourceSelection(null));
    }

    @Test
    void given_no_imports_when_created_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ImportSourceSelection(Map.of()));
    }

    @Test
    void given_the_map_is_changed_after_creation_when_selecting_then_the_selection_is_unchanged() {
        Map<String, ImportHeatSupplyAreas> imports = new HashMap<>(Map.of("berlin", berlinImport));
        ImportSourceSelection copied = new ImportSourceSelection(imports);

        imports.put("hamburg", hamburgImport);

        assertThat(copied.sourceNames()).containsExactly("berlin");
        assertThatIllegalArgumentException().isThrownBy(() -> copied.select("--source=hamburg"));
    }

    // --- test data ---

    /** An import that is never run: the selection only hands it out. */
    private static ImportHeatSupplyAreas importOf(String sourceId) {
        SourceDescription description = new SourceDescription(
                sourceId,
                new License(
                        "dl-de/zero-2-0",
                        "Datenlizenz Deutschland – Zero – Version 2.0",
                        URI.create("https://www.govdata.de/dl-de/zero-2-0")),
                Optional.empty());
        return new ImportHeatSupplyAreas(
                () -> new SourceReadResult(List.of(), List.of()),
                new UnusedStore(),
                description,
                Clock.fixed(Instant.parse("2026-12-18T10:00:00Z"), ZoneOffset.UTC));
    }

    /** Fails on every call, as selecting a source must not touch the store. */
    private static final class UnusedStore implements HeatSupplyAreaStore {

        @Override
        public Optional<SourceLock> tryLock(String sourceId) {
            throw new UnsupportedOperationException("selection must not lock");
        }

        @Override
        public long beginVersion(DataVersionMetadata metadata) {
            throw new UnsupportedOperationException("selection must not write");
        }

        @Override
        public void storeAreas(long versionId, List<ImportedArea> areas) {
            throw new UnsupportedOperationException("selection must not write");
        }

        @Override
        public void activate(long versionId) {
            throw new UnsupportedOperationException("selection must not write");
        }

        @Override
        public void markFailed(long versionId) {
            throw new UnsupportedOperationException("selection must not write");
        }
    }
}
