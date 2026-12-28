package de.myheatplan.adapters.importing.hamburg;

import static de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures.AIR_SOURCE_TYPE_NAME;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures.GEOMETRY_WITH_HOLE;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures.GROUND_SOURCE_TYPE_NAME;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures.INVALID_GEOMETRY;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures.MULTIPART_GEOMETRY;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures.airSourceMember;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures.airSourceMemberWithoutShare;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures.groundSourceMember;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures.groundSourceMemberWithoutShare;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures.isHits;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures.serving;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.RING_SELF_INTERSECTION;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.hits;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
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
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpType;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.usecases.importing.BuildingCheckSource;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedBuildingCheckArea;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/** Reads both layers of the Hamburg heat pump potential WFS (#102, US-301, DS-HH-03). */
class HamburgHeatPumpPotentialSourceTest {

    private static final String GROUND_SOURCE_VALUE = "potenzial_erdwaermepumpen";
    private static final String AIR_SOURCE_VALUE = "potenzial_luftwaermepumpen";
    private static final String GROUND_SOURCE_LAYER = "erdwaermepumpenpotenzial";
    private static final String AIR_SOURCE_LAYER = "luftwaermepumpenpotenzial";

    private static final List<String> TWO_GROUND_SOURCE_AREAS =
            List.of(groundSourceMember("1001", "57"), groundSourceMember("1002", "0"));
    private static final List<String> TWO_AIR_SOURCE_AREAS =
            List.of(airSourceMember("1001", "100"), airSourceMember("1002", "8"));

    private WfsStubServer stub;

    @TempDir
    private Path downloadDirectory;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    // --- description and constants match docs/data-sources.md and the service ---

    @Test
    void given_the_description_then_it_names_the_source_and_the_data_set() {
        assertThat(HamburgHeatPumpPotentialSource.SOURCE_ID).isEqualTo("DS-HH-03");
        assertThat(HamburgHeatPumpPotentialSource.DESCRIPTION.sourceId()).isEqualTo("DS-HH-03");
        assertThat(HamburgHeatPumpPotentialSource.DESCRIPTION.dataSet()).isEqualTo(DataSet.HEAT_PUMP_POTENTIAL);
    }

    @Test
    void given_the_description_then_license_id_name_and_url_match_the_ds_hh_03_row_in_the_data_sources() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-HH-03");

        assertThat(documented.licenseId()).as("documented license id").isEqualTo("dl-de/by-2-0");
        assertThat(documented.licenseUrl())
                .as("documented license url")
                .isEqualTo(URI.create("https://www.govdata.de/dl-de/by-2-0"));
        assertThat(HamburgHeatPumpPotentialSource.DESCRIPTION.license().id()).isEqualTo(documented.licenseId());
        assertThat(HamburgHeatPumpPotentialSource.DESCRIPTION.license().url()).isEqualTo(documented.licenseUrl());
        assertThat(HamburgHeatPumpPotentialSource.DESCRIPTION.license().name()).isEqualTo(documented.licenseName());
    }

    @Test
    void given_the_description_then_the_attribution_text_is_the_required_text_of_the_docs() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-HH-03");

        assertThat(documented.attributionText())
                .as("documented attribution")
                .contains("Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft");
        assertThat(HamburgHeatPumpPotentialSource.DESCRIPTION.attributionText())
                .isEqualTo(documented.attributionText());
    }

    @Test
    void given_the_constants_then_they_name_the_layers_namespace_key_geometry_and_crs_of_the_service() {
        assertThat(HamburgHeatPumpPotentialSource.GROUND_SOURCE_TYPE_NAME).isEqualTo(GROUND_SOURCE_TYPE_NAME);
        assertThat(HamburgHeatPumpPotentialSource.AIR_SOURCE_TYPE_NAME).isEqualTo(AIR_SOURCE_TYPE_NAME);
        assertThat(HamburgHeatPumpPotentialSource.SOURCE_NAMESPACE)
                .isEqualTo("https://registry.gdi-de.org/id/de.hh.up");
        assertThat(HamburgHeatPumpPotentialSource.AREA_KEY).isEqualTo("gebietskennung");
        assertThat(HamburgHeatPumpPotentialSource.GEOMETRY).isEqualTo("geom");
        assertThat(HamburgHeatPumpPotentialSource.SOURCE_SRID).isEqualTo(25832);
    }

    // --- both layers become areas with the right type and value ---

    @Test
    void given_both_layers_when_read_then_each_feature_becomes_a_hamburg_area_with_the_type_and_value_of_its_layer() {
        BuildingCheckSource source = sourceServing(TWO_GROUND_SOURCE_AREAS, TWO_AIR_SOURCE_AREAS);

        BuildingCheckReading result = BuildingCheckReading.of(source);

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        area("1001", HeatPumpType.GROUND_SOURCE, OptionalInt.of(57)),
                        area("1002", HeatPumpType.GROUND_SOURCE, OptionalInt.of(0)),
                        area("1001", HeatPumpType.AIR_SOURCE, OptionalInt.of(100)),
                        area("1002", HeatPumpType.AIR_SOURCE, OptionalInt.of(8)));
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_unsorted_layers_when_read_then_ground_source_areas_come_first_and_each_layer_is_sorted_by_key() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(
                        groundSourceMember("1003", "3"),
                        groundSourceMember("1001", "1"),
                        groundSourceMember("1002", "2")),
                List.of(airSourceMember("1002", "2"), airSourceMember("1003", "3"), airSourceMember("1001", "1"))));

        assertThat(result.areas())
                .extracting(
                        imported -> typeOf(imported),
                        imported -> imported.area().sourceRef().areaKey())
                .containsExactly(
                        tuple(HeatPumpType.GROUND_SOURCE, "1001"),
                        tuple(HeatPumpType.GROUND_SOURCE, "1002"),
                        tuple(HeatPumpType.GROUND_SOURCE, "1003"),
                        tuple(HeatPumpType.AIR_SOURCE, "1001"),
                        tuple(HeatPumpType.AIR_SOURCE, "1002"),
                        tuple(HeatPumpType.AIR_SOURCE, "1003"));
    }

    @Test
    void given_both_layers_when_read_then_hits_and_all_properties_of_each_layer_are_requested_once() {
        sourceServing(TWO_GROUND_SOURCE_AREAS, TWO_AIR_SOURCE_AREAS).read(batch -> {});

        assertThat(stub.requests())
                .extracting(request -> request.parameter("TYPENAMES"), HamburgHeatPumpPotentialWfsFixtures::isHits)
                .containsExactlyInAnyOrder(
                        tuple(GROUND_SOURCE_TYPE_NAME, true),
                        tuple(GROUND_SOURCE_TYPE_NAME, false),
                        tuple(AIR_SOURCE_TYPE_NAME, true),
                        tuple(AIR_SOURCE_TYPE_NAME, false));
        assertThat(stub.requests())
                .allSatisfy(request -> assertThat(request.parameters()).doesNotContainKey("PROPERTYNAME"));
    }

    @Test
    void given_areas_with_several_polygons_and_a_hole_when_read_then_they_are_kept_as_2d_wkb_in_25832()
            throws ParseException {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(groundSourceMember("1001", "57", MULTIPART_GEOMETRY)),
                List.of(airSourceMember("1001", "57", GEOMETRY_WITH_HOLE))));

        assertThat(result.areas())
                .hasSize(2)
                .allSatisfy(imported -> assertThat(imported.geometry().srid()).isEqualTo(25832));
        Geometry multipart = decoded(result.areas().get(0));
        assertThat(multipart).isInstanceOf(MultiPolygon.class);
        assertThat(multipart.getNumGeometries()).isEqualTo(2);
        assertThat(multipart.getCoordinate().getZ()).isNaN();
        Geometry withHole = decoded(result.areas().get(1));
        assertThat(withHole.getNumGeometries()).isEqualTo(1);
        assertThat(((Polygon) withHole.getGeometryN(0)).getNumInteriorRing()).isEqualTo(1);
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_a_successful_read_when_it_returns_then_the_download_directory_is_empty() throws IOException {
        BuildingCheckReading result =
                BuildingCheckReading.of(sourceServing(TWO_GROUND_SOURCE_AREAS, TWO_AIR_SOURCE_AREAS));

        assertThat(result.areas()).hasSize(4);
        assertDownloadDirectoryIsEmpty();
    }

    // --- missing values ---

    @Test
    void given_an_absent_value_when_read_then_the_share_is_missing_not_0_and_there_is_no_anomaly() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(groundSourceMemberWithoutShare("1001")), List.of(airSourceMemberWithoutShare("1001"))));

        assertBothSharesAreMissing(result);
        assertThat(result.anomalies()).isEmpty();
    }

    @ParameterizedTest(name = "value \"{0}\"")
    @ValueSource(strings = {"", "  "})
    void given_an_empty_value_when_read_then_the_share_is_missing_not_0_and_there_is_no_anomaly(String empty) {
        BuildingCheckReading result = BuildingCheckReading.of(
                sourceServing(List.of(groundSourceMember("1001", empty)), List.of(airSourceMember("1001", empty))));

        assertBothSharesAreMissing(result);
        assertThat(result.anomalies()).isEmpty();
    }

    // --- unusable values and geometries ---

    @ParameterizedTest(name = "value \"{0}\"")
    @ValueSource(strings = {"101", "-1", "+5", "12,5", "57.0", "99999999999", "abc"})
    void given_a_value_that_is_no_integer_from_0_to_100_when_read_then_it_is_missing_and_reported(String unusable) {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(groundSourceMember("1001", unusable)), List.of(airSourceMember("1001", unusable))));

        assertBothSharesAreMissing(result);
        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly("1001", GROUND_SOURCE_VALUE, unusable),
                        new SourceAnomaly("1001", AIR_SOURCE_VALUE, unusable));
    }

    @Test
    void given_an_invalid_geometry_when_read_then_the_area_keeps_its_value_and_geometry_and_is_reported()
            throws ParseException {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(groundSourceMember("1001", "57", INVALID_GEOMETRY)), List.of(airSourceMember("1001", "8"))));

        ImportedBuildingCheckArea invalid = result.areas().getFirst();
        assertThat(invalid.area()).isEqualTo(area("1001", HeatPumpType.GROUND_SOURCE, OptionalInt.of(57)));
        assertThat(decoded(invalid).isValid()).as("passed on unrepaired").isFalse();
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly("1001", SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION));
    }

    // --- differences between the layers ---

    @Test
    void given_keys_in_only_one_layer_when_read_then_the_areas_are_stored_and_the_differences_reported_by_key() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(groundSourceMember("1002", "2"), groundSourceMember("1003", "3")),
                List.of(airSourceMember("1001", "1"), airSourceMember("1002", "2"))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        area("1002", HeatPumpType.GROUND_SOURCE, OptionalInt.of(2)),
                        area("1003", HeatPumpType.GROUND_SOURCE, OptionalInt.of(3)),
                        area("1001", HeatPumpType.AIR_SOURCE, OptionalInt.of(1)),
                        area("1002", HeatPumpType.AIR_SOURCE, OptionalInt.of(2)));
        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly("1001", GROUND_SOURCE_LAYER, SourceAnomaly.MISSING),
                        new SourceAnomaly("1003", AIR_SOURCE_LAYER, SourceAnomaly.MISSING));
    }

    @Test
    void given_anomalies_of_every_kind_when_read_then_they_are_ordered_by_layer_key_and_value_before_geometry() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(groundSourceMember("1003", "abc"), groundSourceMember("1002", "101", INVALID_GEOMETRY)),
                List.of(airSourceMember("1002", "-1"), airSourceMember("1001", "1", INVALID_GEOMETRY))));

        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly("1002", GROUND_SOURCE_VALUE, "101"),
                        new SourceAnomaly("1002", SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION),
                        new SourceAnomaly("1003", GROUND_SOURCE_VALUE, "abc"),
                        new SourceAnomaly("1001", SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION),
                        new SourceAnomaly("1002", AIR_SOURCE_VALUE, "-1"),
                        new SourceAnomaly("1001", GROUND_SOURCE_LAYER, SourceAnomaly.MISSING),
                        new SourceAnomaly("1003", AIR_SOURCE_LAYER, SourceAnomaly.MISSING));
    }

    // --- failures ---

    @ParameterizedTest(name = "{0} announces {1} instead of 2")
    @CsvSource({
        GROUND_SOURCE_TYPE_NAME + ", 1",
        GROUND_SOURCE_TYPE_NAME + ", 3",
        AIR_SOURCE_TYPE_NAME + ", 1",
        AIR_SOURCE_TYPE_NAME + ", 3"
    })
    void given_a_hits_count_other_than_the_number_of_features_in_one_layer_when_read_then_it_fails(
            String typeName, String announced) throws IOException {
        HamburgHeatPumpPotentialSource source = sourceAnswering(overriding(
                request -> isHits(request) && typeName.equals(request.parameter("TYPENAMES")),
                StubResponse.ok(hits(announced))));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining(localName(typeName));
        assertDownloadDirectoryIsEmpty();
    }

    @Test
    void given_an_empty_ground_source_layer_when_read_then_it_fails_and_names_the_layer() {
        HamburgHeatPumpPotentialSource source = sourceServing(List.of(), TWO_AIR_SOURCE_AREAS);

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining(GROUND_SOURCE_LAYER);
    }

    @Test
    void given_an_empty_air_source_layer_when_read_then_it_fails_and_names_the_layer() {
        HamburgHeatPumpPotentialSource source = sourceServing(TWO_GROUND_SOURCE_AREAS, List.of());

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining(AIR_SOURCE_LAYER);
    }

    @Test
    void given_a_duplicate_key_in_the_ground_source_layer_when_read_then_it_fails_and_names_the_key() {
        HamburgHeatPumpPotentialSource source = sourceServing(
                List.of(groundSourceMember("1001", "57"), groundSourceMember("1001", "57")), TWO_AIR_SOURCE_AREAS);

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining("1001");
    }

    @Test
    void given_a_duplicate_key_in_the_air_source_layer_when_read_then_it_fails_and_names_the_key() {
        HamburgHeatPumpPotentialSource source = sourceServing(
                TWO_GROUND_SOURCE_AREAS, List.of(airSourceMember("1002", "8"), airSourceMember("1002", "8")));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining("1002");
    }

    @Test
    void given_a_feature_without_geometry_when_read_then_it_fails_and_names_the_area() {
        HamburgHeatPumpPotentialSource source = sourceServing(
                TWO_GROUND_SOURCE_AREAS, List.of(airSourceMember("1001", "100"), airSourceMember("1002", "8", "")));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining("area 1002 has no polygon geometry");
    }

    @ParameterizedTest(name = "{0}, hits request: {1}")
    @CsvSource({
        GROUND_SOURCE_TYPE_NAME + ", true",
        GROUND_SOURCE_TYPE_NAME + ", false",
        AIR_SOURCE_TYPE_NAME + ", true",
        AIR_SOURCE_TYPE_NAME + ", false"
    })
    void given_http_500_for_one_of_the_four_requests_when_read_then_it_fails_without_a_result(
            String typeName, boolean hitsRequest) throws IOException {
        HamburgHeatPumpPotentialSource source = sourceAnswering(overriding(
                request -> isHits(request) == hitsRequest && typeName.equals(request.parameter("TYPENAMES")),
                StubResponse.status(500, "Internal Server Error")));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> source.read(batch -> {}));
        assertDownloadDirectoryIsEmpty();
    }

    // --- hand-over in batches (#146) ---

    @Test
    void given_both_layers_when_read_then_each_layer_is_handed_over_as_one_batch() {
        BuildingCheckReading result =
                BuildingCheckReading.of(sourceServing(TWO_GROUND_SOURCE_AREAS, TWO_AIR_SOURCE_AREAS));

        assertThat(result.batches())
                .extracting(batch ->
                        batch.stream().map(ImportedBuildingCheckArea::area).toList())
                .containsExactly(
                        List.of(
                                area("1001", HeatPumpType.GROUND_SOURCE, OptionalInt.of(57)),
                                area("1002", HeatPumpType.GROUND_SOURCE, OptionalInt.of(0))),
                        List.of(
                                area("1001", HeatPumpType.AIR_SOURCE, OptionalInt.of(100)),
                                area("1002", HeatPumpType.AIR_SOURCE, OptionalInt.of(8))));
    }

    @Test
    void given_an_unusable_second_layer_when_read_then_it_fails_and_nothing_is_handed_over() {
        HamburgHeatPumpPotentialSource source = sourceServing(TWO_GROUND_SOURCE_AREAS, List.of());
        List<List<ImportedBuildingCheckArea>> batches = new ArrayList<>();

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> source.read(batches::add));
        assertThat(batches).isEmpty();
    }

    @Test
    void given_the_consumer_fails_when_read_then_its_exception_propagates_and_no_further_batch_is_handed_over() {
        HamburgHeatPumpPotentialSource source = sourceServing(TWO_GROUND_SOURCE_AREAS, TWO_AIR_SOURCE_AREAS);
        IllegalStateException failure = new IllegalStateException("insert failed");
        List<List<ImportedBuildingCheckArea>> batches = new ArrayList<>();

        assertThatThrownBy(() -> source.read(batch -> {
                    batches.add(batch);
                    throw failure;
                }))
                .isSameAs(failure);
        assertThat(batches).hasSize(1);
    }

    // --- constructor ---

    @Test
    void given_a_null_ground_source_client_when_created_then_it_fails() {
        HamburgWfsClient client = new HamburgWfsClient(HamburgWfsSettings.defaults(), WfsStubServer.httpClient());

        assertThatNullPointerException().isThrownBy(() -> new HamburgHeatPumpPotentialSource(null, client, parser()));
    }

    @Test
    void given_a_null_air_source_client_when_created_then_it_fails() {
        HamburgWfsClient client = new HamburgWfsClient(HamburgWfsSettings.defaults(), WfsStubServer.httpClient());

        assertThatNullPointerException().isThrownBy(() -> new HamburgHeatPumpPotentialSource(client, null, parser()));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        HamburgWfsClient client = new HamburgWfsClient(HamburgWfsSettings.defaults(), WfsStubServer.httpClient());

        assertThatNullPointerException().isThrownBy(() -> new HamburgHeatPumpPotentialSource(client, client, null));
    }

    // --- stub service and test data ---

    private HamburgHeatPumpPotentialSource sourceServing(List<String> groundSource, List<String> airSource) {
        return sourceAnswering(serving(groundSource, airSource));
    }

    private HamburgHeatPumpPotentialSource sourceAnswering(Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        return new HamburgHeatPumpPotentialSource(
                client(HamburgHeatPumpPotentialSource.GROUND_SOURCE_TYPE_NAME),
                client(HamburgHeatPumpPotentialSource.AIR_SOURCE_TYPE_NAME),
                parser());
    }

    /** The two areas per layer, but the given answer for the matching request. */
    private static Function<StubRequest, StubResponse> overriding(
            Function<StubRequest, Boolean> matches, StubResponse answer) {
        Function<StubRequest, StubResponse> complete = serving(TWO_GROUND_SOURCE_AREAS, TWO_AIR_SOURCE_AREAS);
        return request -> matches.apply(request) ? answer : complete.apply(request);
    }

    /** Wired from the constants of the source, like the import application does. */
    private HamburgWfsClient client(String typeName) {
        return new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), Duration.ofSeconds(5), downloadDirectory),
                WfsStubServer.httpClient(),
                typeName,
                HamburgHeatPumpPotentialSource.PROPERTY_NAMES);
    }

    private static WfsFeatureParser parser() {
        return new WfsFeatureParser(
                HamburgHeatPumpPotentialSource.SOURCE_NAMESPACE,
                HamburgHeatPumpPotentialSource.AREA_KEY,
                HamburgHeatPumpPotentialSource.GEOMETRY,
                HamburgHeatPumpPotentialSource.SOURCE_SRID);
    }

    private static BuildingCheckArea area(String areaKey, HeatPumpType type, OptionalInt share) {
        return new BuildingCheckArea(
                City.HAMBURG, new SourceReference("DS-HH-03", areaKey), new HeatPumpPotential(type, share));
    }

    private static void assertBothSharesAreMissing(BuildingCheckReading result) {
        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        area("1001", HeatPumpType.GROUND_SOURCE, OptionalInt.empty()),
                        area("1001", HeatPumpType.AIR_SOURCE, OptionalInt.empty()));
    }

    private static HeatPumpType typeOf(ImportedBuildingCheckArea imported) {
        return ((HeatPumpPotential) imported.area().fact()).type();
    }

    private static Geometry decoded(ImportedBuildingCheckArea imported) throws ParseException {
        return new WKBReader().read(imported.geometry().wkb());
    }

    private static String localName(String typeName) {
        return typeName.substring(typeName.indexOf(':') + 1);
    }

    private void assertDownloadDirectoryIsEmpty() throws IOException {
        try (Stream<Path> files = Files.list(downloadDirectory)) {
            assertThat(files).isEmpty();
        }
    }
}
