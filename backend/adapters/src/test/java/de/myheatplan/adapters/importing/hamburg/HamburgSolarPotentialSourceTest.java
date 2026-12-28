package de.myheatplan.adapters.importing.hamburg;

import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.EASTING;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.NORTHING;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.SELF_INTERSECTION;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.linkOf;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.member;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.memberThatIsNoBuilding;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.memberWithoutSuitableRoof;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.serving;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.servingOnlyTheHits;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.withInvalidGeometry;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.withValue;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.withoutGeometry;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.withoutValue;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import de.myheatplan.adapters.importing.BuildingCheckReading;
import de.myheatplan.adapters.importing.DataSourcesDocument;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.adapters.importing.wfs.WfsStubServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckArea;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedBuildingCheckArea;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/**
 * Reads the solar potential of the Hamburg buildings from one response in batches against a local stub (#159, US-306,
 * DS-HH-06). How single values are mapped is covered by {@link HamburgSolarPotentialValueMapperTest}.
 */
class HamburgSolarPotentialSourceTest {

    private static final int BATCH_SIZE = 2;
    private static final String LAYER = "gebaeude";
    private static final List<String> PROPERTY_NAMES = List.of(
            "de.hh.up:buildingid",
            "de.hh.up:eignung",
            "de.hh.up:power",
            "de.hh.up:pvarea",
            "de.hh.up:calcurl_pv",
            "de.hh.up:geom");

    @TempDir
    private Path downloadDirectory;

    private WfsStubServer stub;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    // --- criterion 1: description and constants match docs/data-sources.md and the service ---

    @Test
    void given_the_description_then_it_names_the_source_and_the_data_set() {
        assertThat(HamburgSolarPotentialSource.SOURCE_ID).isEqualTo("DS-HH-06");
        assertThat(HamburgSolarPotentialSource.DESCRIPTION.sourceId()).isEqualTo("DS-HH-06");
        assertThat(HamburgSolarPotentialSource.DESCRIPTION.dataSet()).isEqualTo(DataSet.SOLAR_POTENTIAL);
    }

    @Test
    void given_the_description_then_license_and_attribution_match_the_ds_hh_06_entry_in_the_data_sources() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-HH-06");

        assertThat(documented.licenseId()).as("documented license id").isEqualTo("dl-de/by-2-0");
        assertThat(documented.attributionText())
                .as("documented attribution")
                .contains("Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)");
        assertThat(HamburgSolarPotentialSource.DESCRIPTION.license().id()).isEqualTo(documented.licenseId());
        assertThat(HamburgSolarPotentialSource.DESCRIPTION.license().name()).isEqualTo(documented.licenseName());
        assertThat(HamburgSolarPotentialSource.DESCRIPTION.license().url()).isEqualTo(documented.licenseUrl());
        assertThat(HamburgSolarPotentialSource.DESCRIPTION.attributionText()).isEqualTo(documented.attributionText());
    }

    @Test
    void given_the_constants_then_they_name_the_layer_and_its_attributes() {
        assertThat(HamburgSolarPotentialSource.TYPE_NAME).isEqualTo("de.hh.up:gebaeude");
        assertThat(HamburgSolarPotentialSource.SOURCE_NAMESPACE).isEqualTo("https://registry.gdi-de.org/id/de.hh.up");
        assertThat(HamburgSolarPotentialSource.AREA_KEY).isEqualTo("buildingid");
        assertThat(HamburgSolarPotentialSource.GEOMETRY).isEqualTo("geom");
        assertThat(HamburgSolarPotentialSource.SOURCE_SRID).isEqualTo(25832);
        assertThat(HamburgSolarPotentialSource.PROPERTY_NAMES).containsExactlyElementsOf(PROPERTY_NAMES);
    }

    // --- criteria 2, 3 and 4: buildings become areas with their value ---

    @Test
    void given_buildings_of_different_classes_when_read_then_each_becomes_a_hamburg_area_with_its_solar_potential() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(member("5001"), memberWithoutSuitableRoof("5002", "9.5"), memberThatIsNoBuilding("5003"))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        building(
                                "5001",
                                Optional.of(new SolarCapacity(12.5, Optional.of(80.0))),
                                Optional.of(URI.create(linkOf("5001")))),
                        building("5002", Optional.of(new SolarCapacity(0.0, Optional.of(9.5))), Optional.empty()),
                        building("5003", Optional.empty(), Optional.empty()));
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_a_building_when_read_then_its_polygon_is_kept_as_2d_multi_polygon_in_25832() throws ParseException {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(member("5001"))));

        assertThat(result.areas()).hasSize(1);
        ImportedBuildingCheckArea imported = result.areas().getFirst();
        assertThat(imported.geometry().srid()).isEqualTo(25832);
        Geometry geometry = decoded(imported);
        assertThat(geometry).isInstanceOf(MultiPolygon.class);
        assertThat(geometry.getCoordinates()).hasSize(5).startsWith(new Coordinate(EASTING, NORTHING));
        assertThat(geometry.getCoordinate().getZ()).isNaN();
    }

    @Test
    void
            given_a_read_when_it_runs_then_only_the_needed_properties_are_requested_with_one_hits_and_one_feature_request() {
        sourceServing(List.of(member("5001"))).read(batch -> {});

        assertThat(stub.requests())
                .extracting(HamburgSolarPotentialWfsFixtures::isHits)
                .containsExactly(true, false);
        assertThat(stub.requests()).allSatisfy(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo("de.hh.up:gebaeude");
            assertThat(request.parameter("PROPERTYNAME")).isEqualTo(String.join(",", PROPERTY_NAMES));
            assertThat(request.parameters()).doesNotContainKeys("COUNT", "STARTINDEX", "SORTBY");
        });
    }

    // --- criterion 2: batches ---

    @Test
    void given_five_buildings_and_batch_size_two_when_read_then_batches_of_two_two_and_one_arrive_in_document_order() {
        BuildingCheckReading result = BuildingCheckReading.of(
                sourceServing(List.of(member("5005"), member("5001"), member("5004"), member("5002"), member("5003"))));

        assertThat(keysPerBatch(result))
                .containsExactly(List.of("5005", "5001"), List.of("5004", "5002"), List.of("5003"));
    }

    @Test
    void given_twice_the_batch_size_when_read_then_two_full_batches_and_no_empty_batch_arrive() {
        BuildingCheckReading result = BuildingCheckReading.of(
                sourceServing(List.of(member("5001"), member("5002"), member("5003"), member("5004"))));

        assertThat(keysPerBatch(result)).containsExactly(List.of("5001", "5002"), List.of("5003", "5004"));
    }

    /** The broken third building shows that the first batch does not wait for the end of the response. */
    @Test
    void given_a_building_without_geometry_when_read_then_it_fails_names_it_and_the_batch_before_was_handed_over() {
        HamburgSolarPotentialSource source =
                sourceServing(List.of(member("5001"), member("5002"), withoutGeometry(member("5003"))));
        List<List<String>> batches = new ArrayList<>();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> batches.add(keysOf(batch))))
                .withMessageContaining("5003");
        assertThat(batches).containsExactly(List.of("5001", "5002"));
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    // --- criterion 7: repeated building ids ---

    @Test
    void given_an_id_twice_in_a_batch_when_read_then_both_polygons_are_kept_and_the_id_is_reported()
            throws ParseException {
        BuildingCheckReading result = BuildingCheckReading.of(
                sourceServing(List.of(member("5001"), member("5001", EASTING + 50), member("5002"))));

        assertThat(keysPerBatch(result)).containsExactly(List.of("5001", "5001-2"), List.of("5002"));
        assertThat(decoded(result.areas().get(0)).getCoordinate()).isEqualTo(new Coordinate(EASTING, NORTHING));
        assertThat(decoded(result.areas().get(1)).getCoordinate()).isEqualTo(new Coordinate(EASTING + 50, NORTHING));
        assertThat(result.areas().get(1).area().fact())
                .isEqualTo(result.areas().get(0).area().fact());
        assertThat(result.anomalies())
                .extracting(SourceAnomaly::field, SourceAnomaly::value)
                .containsExactly(tuple("buildingid", "5001"));
    }

    @Test
    void given_an_id_twice_in_different_batches_when_read_then_the_second_gets_its_own_key_and_the_id_is_reported() {
        BuildingCheckReading result = BuildingCheckReading.of(
                sourceServing(List.of(member("5001"), member("5002"), member("5001", EASTING + 50))));

        assertThat(keysPerBatch(result)).containsExactly(List.of("5001", "5002"), List.of("5001-2"));
        assertThat(result.anomalies())
                .extracting(SourceAnomaly::field, SourceAnomaly::value)
                .containsExactly(tuple("buildingid", "5001"));
    }

    @Test
    void given_an_id_three_times_when_read_then_the_third_gets_the_key_3_and_both_repetitions_are_reported() {
        BuildingCheckReading result = BuildingCheckReading.of(
                sourceServing(List.of(member("5001"), member("5001", EASTING + 50), member("5001", EASTING + 100))));

        assertThat(keysOf(result.areas())).containsExactly("5001", "5001-2", "5001-3");
        assertThat(result.anomalies())
                .extracting(SourceAnomaly::field, SourceAnomaly::value)
                .containsExactly(tuple("buildingid", "5001"), tuple("buildingid", "5001"));
    }

    // --- criteria 5 and 6: anomalies ---

    @Test
    void given_anomalies_in_several_batches_when_read_then_all_are_returned_and_no_building_is_skipped() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(
                withValue(member("5001"), "pvarea", "0.0"),
                withValue(member("5002"), "power", ""),
                withoutValue(member("5003"), "eignung"))));

        assertThat(keysOf(result.areas())).containsExactly("5001", "5002", "5003");
        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly("5001", "pvarea", "0.0"),
                        new SourceAnomaly("5002", "power", SourceAnomaly.MISSING),
                        new SourceAnomaly("5003", "eignung", SourceAnomaly.MISSING));
    }

    @Test
    void given_an_invalid_geometry_when_read_then_the_building_keeps_value_and_geometry_and_is_reported()
            throws ParseException {
        BuildingCheckReading result =
                BuildingCheckReading.of(sourceServing(List.of(withInvalidGeometry(member("5001")))));

        assertThat(result.areas()).hasSize(1);
        ImportedBuildingCheckArea invalid = result.areas().getFirst();
        assertThat(invalid.area().fact().hasValue()).isTrue();
        assertThat(decoded(invalid).isValid()).as("passed on unrepaired").isFalse();
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly("5001", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION));
    }

    // --- criterion 8: failures ---

    @ParameterizedTest(name = "{0} announced")
    @ValueSource(ints = {2, 4})
    void given_another_number_of_buildings_than_announced_when_read_then_it_fails_and_names_both(int announced) {
        HamburgSolarPotentialSource source =
                sourceAnswering(serving(List.of(member("5001"), member("5002"), member("5003")), announced));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining("3")
                .withMessageContaining(String.valueOf(announced));
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    /** The key of the second polygon is made up, but the building counts like any other. */
    @Test
    void given_a_repeated_id_when_counting_then_both_polygons_count() {
        HamburgSolarPotentialSource source =
                sourceAnswering(serving(List.of(member("5001"), member("5001", EASTING + 50)), 1));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> source.read(batch -> {}));
    }

    @Test
    void given_an_empty_layer_when_read_then_it_fails_names_the_layer_and_hands_over_nothing() {
        HamburgSolarPotentialSource source = sourceServing(List.of());
        List<List<ImportedBuildingCheckArea>> batches = new ArrayList<>();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batches::add))
                .withMessageContaining(LAYER);
        assertThat(batches).isEmpty();
    }

    @Test
    void given_http_500_for_the_features_when_read_then_it_fails_and_hands_over_nothing() {
        HamburgSolarPotentialSource source = sourceAnswering(servingOnlyTheHits(List.of(member("5001"))));
        List<List<ImportedBuildingCheckArea>> batches = new ArrayList<>();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batches::add))
                .withMessageContaining("500");
        assertThat(batches).isEmpty();
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_complete_read_when_it_returns_then_the_temporary_file_is_deleted() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(member("5001"))));

        assertThat(result.areas()).hasSize(1);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_the_consumer_fails_when_read_then_its_exception_propagates_and_the_temporary_file_is_deleted() {
        HamburgSolarPotentialSource source = sourceServing(List.of(member("5001"), member("5002")));
        IllegalStateException failure = new IllegalStateException("insert failed");

        assertThatThrownBy(() -> source.read(batch -> {
                    throw failure;
                }))
                .isSameAs(failure);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    // --- constructor ---

    @Test
    void given_a_null_client_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new HamburgSolarPotentialSource(
                        null, parser(), new HamburgSolarPotentialValueMapper(), BATCH_SIZE));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new HamburgSolarPotentialSource(
                        unconnectedClient(), null, new HamburgSolarPotentialValueMapper(), BATCH_SIZE));
    }

    @Test
    void given_a_null_mapper_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new HamburgSolarPotentialSource(unconnectedClient(), parser(), null, BATCH_SIZE));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void given_a_batch_size_that_is_not_positive_when_created_then_it_fails(int batchSize) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HamburgSolarPotentialSource(
                        unconnectedClient(), parser(), new HamburgSolarPotentialValueMapper(), batchSize));
    }

    // --- stub service and test data ---

    private HamburgSolarPotentialSource sourceServing(List<String> members) {
        return sourceAnswering(serving(members));
    }

    /** Wired from the constants of the source, like the import application does. */
    private HamburgSolarPotentialSource sourceAnswering(Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        return new HamburgSolarPotentialSource(
                client(stub.baseUrl()), parser(), new HamburgSolarPotentialValueMapper(), BATCH_SIZE);
    }

    private HamburgWfsClient unconnectedClient() {
        return client(URI.create("http://127.0.0.1:9/wfs"));
    }

    private HamburgWfsClient client(URI baseUrl) {
        return new HamburgWfsClient(
                new HamburgWfsSettings(baseUrl, Duration.ofSeconds(5), downloadDirectory),
                WfsStubServer.httpClient(),
                HamburgSolarPotentialSource.TYPE_NAME,
                HamburgSolarPotentialSource.PROPERTY_NAMES);
    }

    private static WfsFeatureParser parser() {
        return new WfsFeatureParser(
                HamburgSolarPotentialSource.SOURCE_NAMESPACE,
                HamburgSolarPotentialSource.AREA_KEY,
                HamburgSolarPotentialSource.GEOMETRY,
                HamburgSolarPotentialSource.SOURCE_SRID);
    }

    private static BuildingCheckArea building(String id, Optional<SolarCapacity> capacity, Optional<URI> link) {
        return new BuildingCheckArea(
                City.HAMBURG,
                new SourceReference("DS-HH-06", id),
                new SolarPotential(capacity, Optional.empty(), link, Optional.empty()));
    }

    private static List<List<String>> keysPerBatch(BuildingCheckReading reading) {
        return reading.batches().stream()
                .map(HamburgSolarPotentialSourceTest::keysOf)
                .toList();
    }

    private static List<String> keysOf(List<ImportedBuildingCheckArea> batch) {
        return batch.stream()
                .map(imported -> imported.area().sourceRef().areaKey())
                .toList();
    }

    private static Geometry decoded(ImportedBuildingCheckArea imported) throws ParseException {
        return new WKBReader().read(imported.geometry().wkb());
    }

    private static List<Path> filesIn(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            return files.toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
