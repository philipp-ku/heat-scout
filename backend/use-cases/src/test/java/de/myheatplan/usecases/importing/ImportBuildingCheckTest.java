package de.myheatplan.usecases.importing;

import static de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind.BUILDING_AGE;
import static de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind.BUILDING_TYPE;
import static de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind.HEAT_PUMP_AIR_SOURCE;
import static de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE;
import static de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind.SOLAR_POTENTIAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.entry;

import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckArea;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpType;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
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
 * Unit test of the building check import with hand-written fakes (#102, #146, ADR-0008, ADR-0015). The details of the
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

    private static final List<ImportedBuildingCheckArea> FIRST_BATCH = List.of(
            area("1001", HeatPumpType.GROUND_SOURCE, OptionalInt.of(57)),
            area("1002", HeatPumpType.GROUND_SOURCE, OptionalInt.empty()));
    private static final List<ImportedBuildingCheckArea> SECOND_BATCH =
            List.of(area("1001", HeatPumpType.AIR_SOURCE, OptionalInt.of(0)));
    private static final List<SourceAnomaly> ANOMALIES =
            List.of(new SourceAnomaly("1002", "potenzial_erdwaermepumpen", "abc"));

    /** Hands over two batches and reports one anomaly. */
    private static final BuildingCheckSource SOURCE = sourceServing(List.of(FIRST_BATCH, SECOND_BATCH), ANOMALIES);

    private final RecordingStore store = new RecordingStore();

    // --- store as a new version and activate after success ---

    /** #146 criterion 4: a batch is stored before the source reads the next one, so memory stays bounded. */
    @Test
    void given_two_batches_when_run_then_each_is_stored_at_once_into_one_version_which_is_then_activated() {
        importing(consumer -> {
                    store.events.add("read first batch");
                    consumer.accept(FIRST_BATCH);
                    store.events.add("read second batch");
                    consumer.accept(SECOND_BATCH);
                    return ANOMALIES;
                })
                .run();

        assertThat(store.events)
                .containsExactly(
                        "tryLock " + KEY,
                        "countActiveAreas " + KEY,
                        "beginVersion " + KEY,
                        "read first batch",
                        "storeAreas 42",
                        "read second batch",
                        "storeAreas 42",
                        "activate 42",
                        "deleteOldVersions " + KEY,
                        "unlock");
        assertThat(store.storedBatches).containsExactly(FIRST_BATCH, SECOND_BATCH);
    }

    @Test
    void given_the_source_returns_areas_when_run_then_the_version_has_the_description_and_the_import_date() {
        importing(SOURCE).run();

        assertThat(store.beganMetadata)
                .isEqualTo(new DataVersionMetadata(
                        DESCRIPTION, new DataDate(LocalDate.of(2026, 12, 24), DataDateKind.IMPORT_DATE)));
        assertThat(store.beganMetadata.source().dataSetKey()).isEqualTo(DATA_SET_KEY);
    }

    @Test
    void given_the_source_returns_areas_when_run_then_the_summary_describes_the_stored_version() {
        store.deletedVersionCount = 4;

        BuildingCheckImportSummary summary = importing(SOURCE).run();

        assertThat(summary.versionId()).isEqualTo(VERSION_ID);
        assertThat(summary.deletedVersionCount()).isEqualTo(4);
        assertThat(summary.cleanupFailure()).isEmpty();
        assertThat(summary.anomalies()).isEqualTo(AnomalyStatistics.of(ANOMALIES));
    }

    // --- counts per kind, summed over all batches ---

    @Test
    void given_one_kind_in_several_batches_when_run_then_its_areas_and_missing_values_are_summed() {
        BuildingCheckImportSummary summary = importing(sourceServing(
                        List.of(
                                FIRST_BATCH,
                                SECOND_BATCH,
                                List.of(
                                        area("1003", HeatPumpType.GROUND_SOURCE, OptionalInt.empty()),
                                        area("1002", HeatPumpType.AIR_SOURCE, OptionalInt.of(100)))),
                        List.of()))
                .run();

        assertThat(summary.areaCounts())
                .containsExactly(entry(HEAT_PUMP_GROUND_SOURCE, 3), entry(HEAT_PUMP_AIR_SOURCE, 2));
        assertThat(summary.missingValueCounts())
                .containsExactly(entry(HEAT_PUMP_GROUND_SOURCE, 2), entry(HEAT_PUMP_AIR_SOURCE, 0));
    }

    @Test
    void given_areas_of_one_kind_when_run_then_only_this_kind_is_counted_and_a_value_of_0_is_not_missing() {
        BuildingCheckImportSummary summary =
                importing(sourceServing(List.of(SECOND_BATCH), List.of())).run();

        assertThat(summary.areaCounts()).containsExactly(entry(HEAT_PUMP_AIR_SOURCE, 1));
        assertThat(summary.missingValueCounts()).containsExactly(entry(HEAT_PUMP_AIR_SOURCE, 0));
    }

    @Test
    void given_building_types_and_ages_when_run_then_only_absent_values_count_as_missing() {
        BuildingCheckImportSummary summary = importing(sourceServing(
                        List.of(
                                List.of(
                                        berlinArea("001001", new BuildingType(Optional.empty())),
                                        berlinArea(
                                                "001002", new BuildingType(Optional.of(BuildingTypeCategory.UNKNOWN)))),
                                List.of(
                                        berlinArea("001001", new BuildingAge(Optional.empty())),
                                        berlinArea("001002", new BuildingAge(Optional.of(BuildingAgeClass.MIXED))),
                                        berlinArea(
                                                "001003",
                                                new BuildingAge(
                                                        Optional.of(BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS))))),
                        List.of()))
                .run();

        assertThat(summary.areaCounts()).containsExactly(entry(BUILDING_TYPE, 2), entry(BUILDING_AGE, 3));
        assertThat(summary.missingValueCounts()).containsExactly(entry(BUILDING_TYPE, 1), entry(BUILDING_AGE, 1));
    }

    /** #146 criterion 2: a building with 0 modules has a value; only the one without a capacity is missing. */
    @Test
    void given_solar_potentials_when_run_then_0_modules_are_not_missing() {
        BuildingCheckImportSummary summary = importing(sourceServing(
                        List.of(
                                List.of(berlinArea(
                                        "1", solar(Optional.of(new SolarCapacity(40.0, Optional.of(252.0)))))),
                                List.of(
                                        berlinArea("2", solar(Optional.of(new SolarCapacity(0.0, Optional.of(6.0))))),
                                        berlinArea("3", solar(Optional.empty())))),
                        List.of()))
                .run();

        assertThat(summary.areaCounts()).containsExactly(entry(SOLAR_POTENTIAL, 3));
        assertThat(summary.missingValueCounts()).containsExactly(entry(SOLAR_POTENTIAL, 1));
    }

    @Test
    void given_deleting_old_versions_fails_when_run_then_the_run_succeeds_and_the_summary_reports_the_failure() {
        store.deleteOldVersionsFailure = new IllegalStateException("connection lost");

        BuildingCheckImportSummary summary = importing(SOURCE).run();

        assertThat(summary.cleanupFailure()).contains("connection lost");
        assertThat(summary.deletedVersionCount()).isZero();
        assertThat(store.events).contains("activate 42").doesNotContain("markFailed 42");
    }

    // --- failures leave the active version untouched ---

    @Test
    void given_the_source_fails_after_the_first_batch_when_run_then_the_version_is_marked_failed_with_that_cause() {
        HeatSupplySourceException failure = new HeatSupplySourceException("WFS answered HTTP 500");
        ImportBuildingCheck useCase = importing(consumer -> {
            consumer.accept(FIRST_BATCH);
            throw failure;
        });

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessage("Storing data version 42 of source " + KEY + " failed")
                .withCause(failure);
        assertThat(store.events)
                .containsExactly(
                        "tryLock " + KEY,
                        "countActiveAreas " + KEY,
                        "beginVersion " + KEY,
                        "storeAreas 42",
                        "markFailed 42",
                        "unlock");
    }

    @Test
    void given_the_source_returns_no_areas_when_run_then_the_version_is_marked_failed_and_not_activated() {
        ImportBuildingCheck useCase = importing(sourceServing(List.of(), List.of()));

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessage("Source " + KEY + " returned no areas")
                .withNoCause();
        assertThat(store.events)
                .containsExactly(
                        "tryLock " + KEY, "countActiveAreas " + KEY, "beginVersion " + KEY, "markFailed 42", "unlock");
    }

    @Test
    void given_storing_fails_when_run_then_the_version_is_marked_failed_and_not_activated() {
        IllegalStateException failure = new IllegalStateException("unique constraint violated");
        store.storeAreasFailure = failure;
        ImportBuildingCheck useCase = importing(SOURCE);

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
        ImportBuildingCheck useCase = importing(sourceServing(List.of(areas(0, 4), areas(4, 7)), List.of()));

        assertThatExceptionOfType(ImportFailedException.class)
                .isThrownBy(useCase::run)
                .withMessage(
                        "Source " + KEY + " returned 7 areas, fewer than 80 % of the 10 areas of the active version");
        assertThat(store.events)
                .endsWith("beginVersion " + KEY, "storeAreas 42", "storeAreas 42", "markFailed 42", "unlock")
                .doesNotContain("activate 42", "deleteOldVersions " + KEY);
    }

    @Test
    void given_exactly_80_percent_of_the_active_areas_when_run_then_the_version_is_activated() {
        store.activeAreaCount = OptionalInt.of(10);

        importing(sourceServing(List.of(areas(0, 5), areas(5, 8)), List.of())).run();

        assertThat(store.events).contains("activate 42").doesNotContain("markFailed 42");
    }

    @Test
    void given_another_import_of_the_data_set_is_running_when_run_then_it_fails_without_reading_or_writing() {
        store.lockBusy = true;
        ImportBuildingCheck useCase = importing(consumer -> {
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
                .isThrownBy(() -> new ImportBuildingCheck(SOURCE, null, DESCRIPTION, CLOCK, MAX_AREA_DROP));
    }

    @Test
    void given_a_null_source_description_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportBuildingCheck(SOURCE, store, null, CLOCK, MAX_AREA_DROP));
    }

    @Test
    void given_a_null_clock_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportBuildingCheck(SOURCE, store, DESCRIPTION, null, MAX_AREA_DROP));
    }

    @Test
    void given_a_null_max_area_drop_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportBuildingCheck(SOURCE, store, DESCRIPTION, CLOCK, null));
    }

    // --- fakes and test data ---

    private ImportBuildingCheck importing(BuildingCheckSource source) {
        return new ImportBuildingCheck(source, store, DESCRIPTION, CLOCK, MAX_AREA_DROP);
    }

    /** A source that hands over the given batches in order and returns the given anomalies. */
    private static BuildingCheckSource sourceServing(
            List<List<ImportedBuildingCheckArea>> batches, List<SourceAnomaly> anomalies) {
        return consumer -> {
            batches.forEach(consumer);
            return anomalies;
        };
    }

    /** Ground source areas with the keys 1000 + {@code from} to 1000 + {@code to}, exclusive. */
    private static List<ImportedBuildingCheckArea> areas(int from, int to) {
        return IntStream.range(from, to)
                .mapToObj(
                        index -> area(String.valueOf(1000 + index), HeatPumpType.GROUND_SOURCE, OptionalInt.of(index)))
                .toList();
    }

    private static SolarPotential solar(Optional<SolarCapacity> capacity) {
        return new SolarPotential(capacity, Optional.of(false), Optional.empty(), Optional.empty());
    }

    private static ImportedBuildingCheckArea berlinArea(String areaKey, BuildingCheckFact fact) {
        return new ImportedBuildingCheckArea(
                new BuildingCheckArea(City.BERLIN, new SourceReference("DS-BER-TEST", areaKey), fact),
                new AreaGeometry(new byte[] {1, 2, 3}, 25833));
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
        private final List<List<ImportedBuildingCheckArea>> storedBatches = new ArrayList<>();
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
            storedBatches.add(List.copyOf(areas));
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
