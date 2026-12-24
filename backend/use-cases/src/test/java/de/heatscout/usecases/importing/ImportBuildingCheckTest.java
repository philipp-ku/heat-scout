package de.heatscout.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.heatscout.domain.shared.DataDate;
import de.heatscout.domain.shared.DataDateKind;
import de.heatscout.domain.shared.License;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckArea;
import de.heatscout.domain.shared.buildingcheck.HeatPumpPotential;
import de.heatscout.domain.shared.buildingcheck.HeatPumpType;
import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.domain.shared.heatsupply.SourceReference;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Unit test of the building check import with hand-written fakes (#102, ADR-0008, ADR-0015). The details of the
 * data version flow are covered by {@link DataVersionImportTest}.
 */
class ImportBuildingCheckTest {

    private static final DataSetKey DATA_SET_KEY = new DataSetKey("DS-HH-03", DataSet.HEAT_PUMP_POTENTIAL);
    private static final String KEY = "DS-HH-03 (HEAT_PUMP_POTENTIAL)";
    private static final long VERSION_ID = 42L;
    private static final SourceDescription DESCRIPTION = new SourceDescription(
            "DS-HH-03",
            DataSet.HEAT_PUMP_POTENTIAL,
            new License(
                    "dl-de/by-2-0",
                    "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/by-2-0")),
            Optional.of("Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft"));
    /** 2026-12-24 00:30 in Berlin, still 2026-12-23 in UTC. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-23T23:30:00Z"), ZoneId.of("Europe/Berlin"));
    /** A run must read at least 80 % of the areas of the active version. */
    private static final MaxAreaDrop MAX_AREA_DROP = new MaxAreaDrop(20);

    private static final BuildingCheckReadResult RESULT = new BuildingCheckReadResult(
            List.of(
                    area("1001", HeatPumpType.GROUND_SOURCE, OptionalInt.of(57)),
                    area("1001", HeatPumpType.AIR_SOURCE, OptionalInt.empty())),
            List.of(new SourceAnomaly("1001", "potenzial_luftwaermepumpen", "abc")));

    private final RecordingStore store = new RecordingStore();

    // --- store as a new version and activate after success ---

    @Test
    void given_the_source_returns_areas_when_run_then_they_are_stored_and_activated_under_the_lock_of_the_data_set() {
        importing(() -> {
                    store.events.add("read");
                    return RESULT;
                })
                .run();

        assertThat(store.events)
                .containsExactly(
                        "tryLock " + KEY,
                        "read",
                        "countActiveAreas " + KEY,
                        "beginVersion " + KEY,
                        "storeAreas 42",
                        "activate 42",
                        "deleteOldVersions " + KEY,
                        "unlock");
        assertThat(store.storedAreas).isEqualTo(RESULT.areas());
    }

    @Test
    void given_the_source_returns_areas_when_run_then_the_version_has_the_description_and_the_import_date() {
        importing(() -> RESULT).run();

        assertThat(store.beganMetadata)
                .isEqualTo(new DataVersionMetadata(
                        DESCRIPTION, new DataDate(LocalDate.of(2026, 12, 24), DataDateKind.IMPORT_DATE)));
        assertThat(store.beganMetadata.source().dataSetKey()).isEqualTo(DATA_SET_KEY);
    }

    @Test
    void given_the_source_returns_areas_when_run_then_the_summary_describes_the_stored_version() {
        store.deletedVersionCount = 4;

        BuildingCheckImportSummary summary = importing(() -> RESULT).run();

        assertThat(summary).isEqualTo(BuildingCheckImportSummary.of(VERSION_ID, RESULT, 4, Optional.empty()));
        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
        assertThat(summary.deletedVersionCount()).isEqualTo(4);
    }

    @Test
    void given_deleting_old_versions_fails_when_run_then_the_run_succeeds_and_the_summary_reports_the_failure() {
        store.deleteOldVersionsFailure = new IllegalStateException("connection lost");

        BuildingCheckImportSummary summary = importing(() -> RESULT).run();

        assertThat(summary.cleanupFailure()).contains("connection lost");
        assertThat(summary.deletedVersionCount()).isZero();
        assertThat(store.events).contains("activate 42").doesNotContain("markFailed 42");
    }

    // --- failures leave the active version untouched ---

    @Test
    void given_the_source_fails_when_run_then_the_import_fails_with_that_cause_and_nothing_is_written() {
        HeatSupplySourceException failure = new HeatSupplySourceException("WFS answered HTTP 500");
        ImportBuildingCheck useCase = importing(() -> {
            throw failure;
        });

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessage("Reading source " + KEY + " failed")
                .withCause(failure);
        assertThat(store.events).containsExactly("tryLock " + KEY, "unlock");
    }

    @Test
    void given_the_source_returns_no_areas_when_run_then_the_import_fails_and_nothing_is_written() {
        ImportBuildingCheck useCase = importing(() -> new BuildingCheckReadResult(List.of(), List.of()));

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessage("Source " + KEY + " returned no areas")
                .withNoCause();
        assertThat(store.events).containsExactly("tryLock " + KEY, "unlock");
    }

    @Test
    void given_storing_fails_when_run_then_the_version_is_marked_failed_and_not_activated() {
        IllegalStateException failure = new IllegalStateException("unique constraint violated");
        store.storeAreasFailure = failure;
        ImportBuildingCheck useCase = importing(() -> RESULT);

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining(KEY)
                .withCause(failure);
        assertThat(store.events)
                .endsWith("beginVersion " + KEY, "storeAreas 42", "markFailed 42", "unlock")
                .doesNotContain("activate 42", "deleteOldVersions " + KEY);
    }

    @Test
    void given_fewer_than_80_percent_of_the_active_areas_when_run_then_the_version_is_marked_failed_not_activated() {
        store.activeAreaCount = OptionalInt.of(10);
        ImportBuildingCheck useCase = importing(() -> resultWithAreas(7));

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessage(
                        "Source " + KEY + " returned 7 areas, fewer than 80 % of the 10 areas of the active version");
        assertThat(store.events)
                .endsWith("beginVersion " + KEY, "storeAreas 42", "markFailed 42", "unlock")
                .doesNotContain("activate 42", "deleteOldVersions " + KEY);
    }

    @Test
    void given_exactly_80_percent_of_the_active_areas_when_run_then_the_version_is_activated() {
        store.activeAreaCount = OptionalInt.of(10);

        importing(() -> resultWithAreas(8)).run();

        assertThat(store.events).contains("activate 42").doesNotContain("markFailed 42");
    }

    @Test
    void given_another_import_of_the_data_set_is_running_when_run_then_it_fails_without_reading_or_writing() {
        store.lockBusy = true;
        ImportBuildingCheck useCase = importing(() -> {
            throw new AssertionError("the source must not be read");
        });

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessageContaining("another import")
                .withMessageContaining(KEY);
        assertThat(store.events).containsExactly("tryLock " + KEY);
    }

    // --- constructor ---

    @Test
    void given_a_null_source_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportBuildingCheck(null, store, DESCRIPTION, CLOCK, MAX_AREA_DROP));
    }

    @Test
    void given_a_null_store_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportBuildingCheck(() -> RESULT, null, DESCRIPTION, CLOCK, MAX_AREA_DROP));
    }

    @Test
    void given_a_null_source_description_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportBuildingCheck(() -> RESULT, store, null, CLOCK, MAX_AREA_DROP));
    }

    @Test
    void given_a_null_clock_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportBuildingCheck(() -> RESULT, store, DESCRIPTION, null, MAX_AREA_DROP));
    }

    @Test
    void given_a_null_max_area_drop_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportBuildingCheck(() -> RESULT, store, DESCRIPTION, CLOCK, null));
    }

    // --- fakes and test data ---

    private ImportBuildingCheck importing(BuildingCheckSource source) {
        return new ImportBuildingCheck(source, store, DESCRIPTION, CLOCK, MAX_AREA_DROP);
    }

    private static BuildingCheckReadResult resultWithAreas(int count) {
        return new BuildingCheckReadResult(
                IntStream.range(0, count)
                        .mapToObj(index ->
                                area(String.valueOf(1000 + index), HeatPumpType.GROUND_SOURCE, OptionalInt.of(index)))
                        .toList(),
                List.of());
    }

    private static ImportedBuildingCheckArea area(String areaKey, HeatPumpType type, OptionalInt share) {
        return new ImportedBuildingCheckArea(
                new BuildingCheckArea(
                        City.HAMBURG, new SourceReference("DS-HH-03", areaKey), new HeatPumpPotential(type, share)),
                new AreaGeometry(new byte[] {1, 2, 3}, 25832));
    }

    /** Records every call in order. Without an explicit count there is no active version. */
    private static final class RecordingStore implements BuildingCheckStore {

        private final List<String> events = new ArrayList<>();
        private boolean lockBusy;
        private OptionalInt activeAreaCount = OptionalInt.empty();
        private DataVersionMetadata beganMetadata;
        private List<ImportedBuildingCheckArea> storedAreas = List.of();
        private RuntimeException storeAreasFailure;
        private int deletedVersionCount;
        private RuntimeException deleteOldVersionsFailure;

        @Override
        public Optional<SourceLock> tryLock(DataSetKey dataSetKey) {
            events.add("tryLock " + dataSetKey);
            return lockBusy ? Optional.empty() : Optional.of(() -> events.add("unlock"));
        }

        @Override
        public OptionalInt countActiveAreas(DataSetKey dataSetKey) {
            events.add("countActiveAreas " + dataSetKey);
            return activeAreaCount;
        }

        @Override
        public long beginVersion(DataVersionMetadata metadata) {
            events.add("beginVersion " + metadata.source().dataSetKey());
            beganMetadata = metadata;
            return VERSION_ID;
        }

        @Override
        public void storeAreas(long versionId, List<ImportedBuildingCheckArea> areas) {
            events.add("storeAreas " + versionId);
            failIfSet(storeAreasFailure);
            storedAreas = List.copyOf(areas);
        }

        @Override
        public void activate(long versionId) {
            events.add("activate " + versionId);
        }

        @Override
        public void markFailed(long versionId) {
            events.add("markFailed " + versionId);
        }

        @Override
        public int deleteOldVersions(DataSetKey dataSetKey) {
            events.add("deleteOldVersions " + dataSetKey);
            failIfSet(deleteOldVersionsFailure);
            return deletedVersionCount;
        }

        private static void failIfSet(RuntimeException failure) {
            if (failure != null) {
                throw failure;
            }
        }
    }
}
