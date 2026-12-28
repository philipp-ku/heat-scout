package de.myheatplan.app.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.License;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.DataSetKey;
import de.myheatplan.usecases.importing.DataVersionMetadata;
import de.myheatplan.usecases.importing.HeatSupplyAreaStore;
import de.myheatplan.usecases.importing.ImportHeatSupplyAreas;
import de.myheatplan.usecases.importing.ImportRun;
import de.myheatplan.usecases.importing.ImportedArea;
import de.myheatplan.usecases.importing.MaxAreaDrop;
import de.myheatplan.usecases.importing.SourceDescription;
import de.myheatplan.usecases.importing.SourceLock;
import de.myheatplan.usecases.importing.SourceReadResult;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * Unit test of the selection of the one source an import run imports (#51 decision 1, #57): the source name
 * parsed from {@code --source=<name>} by {@link SourceArgument} selects exactly one import; an unknown name
 * fails with a message that lists the known sources.
 */
class ImportSourceSelectionTest {

    private final ImportHeatSupplyAreas berlinImport = importOf("DS-BER-01");
    private final ImportHeatSupplyAreas hamburgImport = importOf("DS-HH-04");
    private final ImportSourceSelection selection =
            new ImportSourceSelection(Map.of("berlin", berlinImport, "hamburg", hamburgImport));

    // --- select: one source per run ---

    @Test
    void given_the_name_hamburg_when_selecting_then_the_hamburg_import_is_returned() {
        assertThat(selection.select("hamburg")).isSameAs(hamburgImport);
    }

    @Test
    void given_the_name_berlin_when_selecting_then_the_berlin_import_is_returned() {
        assertThat(selection.select("berlin")).isSameAs(berlinImport);
    }

    @Test
    void given_an_unknown_name_when_selecting_then_it_fails_with_a_message_naming_it_and_listing_the_known_sources() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> selection.select("bremen"))
                .withMessageContaining("bremen")
                .withMessageContaining("berlin, hamburg");
    }

    // --- #69: every import run can be selected, e.g. the address import ---

    @Test
    void given_an_address_import_run_next_to_the_heat_supply_imports_when_selecting_it_then_that_run_is_returned() {
        ImportRun addressImport = () -> {
            throw new UnsupportedOperationException("selection must not run an import");
        };
        ImportSourceSelection withAddresses = new ImportSourceSelection(
                Map.of("berlin", berlinImport, "berlin-addresses", addressImport, "hamburg", hamburgImport));

        assertThat(withAddresses.select("berlin-addresses")).isSameAs(addressImport);
        assertThat(withAddresses.select("berlin")).isSameAs(berlinImport);
        assertThat(withAddresses.sourceNames()).containsExactly("berlin", "berlin-addresses", "hamburg");
    }

    @Test
    void given_the_solar_potential_import_next_to_other_imports_when_selecting_it_then_that_run_is_returned() {
        ImportRun solarImport = () -> {
            throw new UnsupportedOperationException("selection must not run an import");
        };
        ImportSourceSelection withSolar = new ImportSourceSelection(
                Map.of("hamburg", hamburgImport, "berlin-solar-potential", solarImport, "berlin", berlinImport));

        assertThat(withSolar.select("berlin-solar-potential")).isSameAs(solarImport);
        assertThat(withSolar.sourceNames()).containsExactly("berlin", "berlin-solar-potential", "hamburg");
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
        assertThatIllegalArgumentException().isThrownBy(() -> copied.select("hamburg"));
    }

    // --- test data ---

    /** An import that is never run: the selection only hands it out. */
    private static ImportHeatSupplyAreas importOf(String sourceId) {
        SourceDescription description = new SourceDescription(
                sourceId,
                DataSet.HEAT_SUPPLY_AREAS,
                new License(
                        "dl-de/zero-2-0",
                        "Datenlizenz Deutschland – Zero – Version 2.0",
                        URI.create("https://www.govdata.de/dl-de/zero-2-0")),
                Optional.empty());
        return new ImportHeatSupplyAreas(
                () -> new SourceReadResult(List.of(), List.of()),
                new UnusedStore(),
                description,
                Clock.fixed(Instant.parse("2026-12-18T10:00:00Z"), ZoneOffset.UTC),
                new MaxAreaDrop(MaxAreaDrop.DEFAULT_PERCENT));
    }

    /** Fails on every call, as selecting a source must not touch the store. */
    private static final class UnusedStore implements HeatSupplyAreaStore {

        @Override
        public Optional<SourceLock> tryLock(DataSetKey dataSetKey) {
            throw new UnsupportedOperationException("selection must not lock");
        }

        @Override
        public OptionalInt countActiveAreas(DataSetKey dataSetKey) {
            throw new UnsupportedOperationException("selection must not read the store");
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

        @Override
        public int deleteOldVersions(DataSetKey dataSetKey) {
            throw new UnsupportedOperationException("selection must not write");
        }
    }
}
