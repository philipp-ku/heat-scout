package de.myheatplan.adapters.importing.hamburg;

import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.BIOGENIC;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.ELECTRIC;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.FOSSIL;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.HEAT_NETWORK;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.REAL_AREA;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.REAL_AREA_WITHOUT_SHARES;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.TYPE_NAME;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.UNKNOWN;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.member;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.memberWithoutShares;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.serving;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.servingWithCount;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.withGeometryOf;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.withoutGeometry;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.RING_SELF_INTERSECTION;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.TARGET_INVALID_RING;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.TARGET_MULTIPART;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.TARGET_WITH_HOLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.adapters.importing.BuildingCheckReading;
import de.myheatplan.adapters.importing.DataSourcesDocument;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.adapters.importing.wfs.WfsStubServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckArea;
import de.myheatplan.domain.shared.buildingcheck.HeatingMix;
import de.myheatplan.domain.shared.buildingcheck.HeatingShares;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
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
import java.util.Optional;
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

/** Reads the shares per heating type of the Hamburg WFS of the current heat supply (#110, US-304, DS-HH-01). */
class HamburgHeatingMixSourceTest {

    private static final String LAYER = "aktuelle_waermeversorgung_kwp";
    private static final String CREDIT = "Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und"
            + " Agrarwirtschaft / Aktuelle Wärmeversorgung - kommunale Wärmeplanung Hamburg";
    private static final String SUM_FIELD = "sum of building shares";
    private static final ShareSumTolerance EXACT = new ShareSumTolerance(0.0);
    private static final String KEY_1 = "BG00001";
    private static final String KEY_2 = "BG00002";
    private static final String KEY_3 = "BG00003";

    private static final List<String> TWO_AREAS =
            List.of(member(KEY_1, "35", "21", "4", "30", "10"), member(KEY_2, "0", "0", "0", "100", "0"));

    private WfsStubServer stub;

    @TempDir
    private Path downloadDirectory;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    // --- description and constants match docs/data-sources.md and the service, AC4 and AC6 ---

    @Test
    void given_the_description_then_it_names_the_source_and_the_data_set() {
        assertThat(HamburgHeatingMixSource.SOURCE_ID).isEqualTo("DS-HH-01");
        assertThat(HamburgHeatingMixSource.DESCRIPTION.sourceId()).isEqualTo("DS-HH-01");
        assertThat(HamburgHeatingMixSource.DESCRIPTION.dataSet()).isEqualTo(DataSet.HEATING_MIX);
    }

    @Test
    void given_the_description_then_license_and_voluntary_attribution_match_the_ds_hh_01_entry_in_the_data_sources() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-HH-01");

        assertThat(documented.licenseId()).as("documented license id").isEqualTo("dl-de/zero-2-0");
        assertThat(documented.licenseUrl())
                .as("documented license url")
                .isEqualTo(URI.create("https://www.govdata.de/dl-de/zero-2-0"));
        assertThat(documented.attributionText()).as("documented attribution").contains(CREDIT);
        assertThat(HamburgHeatingMixSource.DESCRIPTION.license().id()).isEqualTo(documented.licenseId());
        assertThat(HamburgHeatingMixSource.DESCRIPTION.license().url()).isEqualTo(documented.licenseUrl());
        assertThat(HamburgHeatingMixSource.DESCRIPTION.license().name()).isEqualTo(documented.licenseName());
        assertThat(HamburgHeatingMixSource.DESCRIPTION.attributionText()).isEqualTo(documented.attributionText());
    }

    @Test
    void given_the_constants_then_they_name_the_layer_namespace_key_geometry_and_crs_of_the_service() {
        assertThat(HamburgHeatingMixSource.TYPE_NAME).isEqualTo("de.hh.up:aktuelle_waermeversorgung_kwp");
        assertThat(HamburgHeatingMixSource.SOURCE_NAMESPACE).isEqualTo("https://registry.gdi-de.org/id/de.hh.up");
        assertThat(HamburgHeatingMixSource.AREA_KEY).isEqualTo("gebietseinheit");
        assertThat(HamburgHeatingMixSource.GEOMETRY).isEqualTo("geom");
        assertThat(HamburgHeatingMixSource.SOURCE_SRID).isEqualTo(25832);
    }

    @Test
    void given_the_constants_then_the_properties_are_the_key_the_five_shares_and_the_geometry() {
        assertThat(HamburgHeatingMixSource.PROPERTY_NAMES)
                .containsExactly(
                        "de.hh.up:gebietseinheit",
                        "de.hh.up:waermenetzgebundene_gebaeude",
                        "de.hh.up:gebaeude_waermeversorgung_elektrisch",
                        "de.hh.up:gebaeude_waermeversorgung_biogen",
                        "de.hh.up:gebaeude_waermeversorgung_fossil",
                        "de.hh.up:gebaeude_waermeversorgung_unbekannt",
                        "de.hh.up:geom");
    }

    // --- requests ---

    @Test
    void given_the_layer_when_read_then_hits_and_only_the_seven_needed_properties_are_requested_once() {
        sourceServing(TWO_AREAS).read(batch -> {});

        assertThat(stub.requests())
                .extracting(HamburgWfsFixtures::isHits)
                .as("hits request first, then GetFeature")
                .containsExactly(true, false);
        assertThat(stub.requests()).allSatisfy(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo(TYPE_NAME);
            assertThat(request.parameter("PROPERTYNAME").split(","))
                    .containsExactlyInAnyOrder(
                            "de.hh.up:gebietseinheit",
                            "de.hh.up:" + HEAT_NETWORK,
                            "de.hh.up:" + ELECTRIC,
                            "de.hh.up:" + BIOGENIC,
                            "de.hh.up:" + FOSSIL,
                            "de.hh.up:" + UNKNOWN,
                            "de.hh.up:geom");
        });
    }

    // --- every area unit with its five shares and its geometry, AC1 and AC6 ---

    /** Five different values, so that no two attributes can be confused unnoticed; the second area is a real one. */
    @Test
    void given_the_layer_when_read_then_each_attribute_reaches_its_share_of_a_hamburg_area() {
        BuildingCheckReading result =
                read(member(KEY_1, "35", "21", "4", "30", "10"), member(REAL_AREA, "0", "21", "0", "78", "1"));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(area(KEY_1, 35, 21, 4, 30, 10), area(REAL_AREA, 0, 21, 0, 78, 1));
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_an_unsorted_layer_when_read_then_the_areas_are_handed_over_as_one_batch_sorted_by_key() {
        BuildingCheckReading result = read(
                member(KEY_3, "0", "0", "100", "0", "0"),
                member(KEY_1, "100", "0", "0", "0", "0"),
                member(KEY_2, "0", "100", "0", "0", "0"));

        assertThat(result.batches()).hasSize(1);
        assertThat(result.batches().getFirst())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        area(KEY_1, 100, 0, 0, 0, 0), area(KEY_2, 0, 100, 0, 0, 0), area(KEY_3, 0, 0, 100, 0, 0));
    }

    /** 239 area units have 100 percent unknown, which is a statement of the source. */
    @Test
    void given_100_percent_unknown_when_read_then_it_is_a_value_and_not_reported() {
        BuildingCheckReading result = read(member(KEY_1, "0", "0", "0", "0", "100"));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(area(KEY_1, 0, 0, 0, 0, 100));
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_areas_with_several_polygons_and_a_hole_when_read_then_they_are_kept_as_2d_wkb_in_25832()
            throws ParseException {
        BuildingCheckReading result = read(
                withGeometryOf(member(KEY_1, "35", "21", "4", "30", "10"), TARGET_MULTIPART),
                withGeometryOf(member(KEY_2, "0", "0", "0", "100", "0"), TARGET_WITH_HOLE));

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
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(TWO_AREAS));

        assertThat(result.areas()).hasSize(2);
        assertDownloadDirectoryIsEmpty();
    }

    // --- no information, AC2 ---

    @Test
    void given_an_area_without_any_share_when_read_then_it_has_no_information_and_nothing_is_reported() {
        BuildingCheckReading result = read(memberWithoutShares(REAL_AREA_WITHOUT_SHARES));

        assertHasNoInformation(result, REAL_AREA_WITHOUT_SHARES);
        assertThat(result.anomalies()).isEmpty();
    }

    /** The feature parser treats an empty element like an absent one. */
    @ParameterizedTest(name = "value \"{0}\"")
    @ValueSource(strings = {"", "  "})
    void given_only_empty_shares_when_read_then_the_area_has_no_information_and_nothing_is_reported(String empty) {
        BuildingCheckReading result = read(member(KEY_1, empty, empty, empty, empty, empty));

        assertHasNoInformation(result, KEY_1);
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_shares_that_are_all_0_when_read_then_the_area_has_no_information_and_nothing_is_reported() {
        BuildingCheckReading result = read(member(KEY_1, "0", "0", "0", "0", "0"));

        assertHasNoInformation(result, KEY_1);
        assertThat(result.anomalies()).isEmpty();
    }

    // --- shares that add up to neither 0 nor 100, AC3 ---

    @ParameterizedTest(name = "{0} + {1} + {2} + {3} + {4} = {5}")
    @CsvSource({"0, 21, 0, 77, 1, 99", "0, 21, 0, 79, 1, 101", "0, 0, 1, 0, 0, 1", "100, 100, 100, 100, 100, 500"})
    void given_shares_with_another_sum_when_read_then_the_area_has_no_information_and_the_sum_is_reported(
            String heatNetwork, String electric, String biogenic, String fossil, String unknown, String sum) {
        BuildingCheckReading result = read(member(KEY_1, heatNetwork, electric, biogenic, fossil, unknown));

        assertHasNoInformation(result, KEY_1);
        assertThat(result.anomalies()).containsExactly(new SourceAnomaly(KEY_1, SUM_FIELD, sum));
    }

    @ParameterizedTest(name = "tolerance {0}: {1} + 21 + 0 + {2} + 1")
    @CsvSource({"1.0, 0, 77", "1.0, 0, 79", "1.0, 0, 78", "1.5, 0, 79", "2.0, 0, 76", "2.0, 0, 80"})
    void given_a_sum_within_the_tolerance_when_read_then_the_shares_are_kept_unchanged_and_nothing_is_reported(
            double tolerance, int heatNetwork, int fossil) {
        BuildingCheckReading result = readWithTolerance(
                tolerance, member(KEY_1, String.valueOf(heatNetwork), "21", "0", String.valueOf(fossil), "1"));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(area(KEY_1, heatNetwork, 21, 0, fossil, 1));
        assertThat(result.anomalies()).isEmpty();
    }

    @ParameterizedTest(name = "tolerance {0}: fossil {1}, sum {2}")
    @CsvSource({"0.0, 77, 99", "0.9, 77, 99", "1.0, 76, 98", "1.0, 80, 102", "1.9, 80, 102"})
    void given_a_sum_outside_the_tolerance_when_read_then_the_area_has_no_information_and_the_sum_is_reported(
            double tolerance, String fossil, String sum) {
        BuildingCheckReading result = readWithTolerance(tolerance, member(KEY_1, "0", "21", "0", fossil, "1"));

        assertHasNoInformation(result, KEY_1);
        assertThat(result.anomalies()).containsExactly(new SourceAnomaly(KEY_1, SUM_FIELD, sum));
    }

    // --- only some shares present ---

    /** The present shares add up to 100, 0 or something else; an empty column is an absent element. */
    @ParameterizedTest(name = "{0}, {1}, {2}, {3}, {4}: {5} is missing")
    @CsvSource({
        ", 21, 0, 78, 1, " + HEAT_NETWORK,
        "0, , 0, 78, 1, " + ELECTRIC,
        "0, 21, , 78, 1, " + BIOGENIC,
        "0, 21, 0, , 1, " + FOSSIL,
        "0, 21, 0, 78, , " + UNKNOWN,
        "0, 0, 0, , 0, " + FOSSIL,
        "0, , 0, , , " + ELECTRIC,
        ", , , , 100, " + HEAT_NETWORK
    })
    void given_only_some_shares_when_read_then_the_area_has_no_information_and_the_first_missing_one_is_reported(
            String heatNetwork, String electric, String biogenic, String fossil, String unknown, String firstMissing) {
        BuildingCheckReading result = read(member(KEY_1, heatNetwork, electric, biogenic, fossil, unknown));

        assertHasNoInformation(result, KEY_1);
        assertThat(result.anomalies()).containsExactly(new SourceAnomaly(KEY_1, firstMissing, SourceAnomaly.MISSING));
    }

    @Test
    void given_one_empty_share_among_others_when_read_then_it_is_reported_as_missing() {
        BuildingCheckReading result = read(member(KEY_1, "0", "21", "", "78", "1"));

        assertHasNoInformation(result, KEY_1);
        assertThat(result.anomalies()).containsExactly(new SourceAnomaly(KEY_1, BIOGENIC, SourceAnomaly.MISSING));
    }

    // --- unusable values ---

    @ParameterizedTest(name = "value \"{0}\"")
    @ValueSource(strings = {"101", "-1", "+5", "12,5", "78.0", "99999999999", "abc"})
    void given_a_share_that_is_no_integer_from_0_to_100_when_read_then_it_is_reported_with_its_raw_value(
            String unusable) {
        BuildingCheckReading result = read(member(KEY_1, "0", "21", "0", unusable, "1"));

        assertHasNoInformation(result, KEY_1);
        assertThat(result.anomalies()).containsExactly(new SourceAnomaly(KEY_1, FOSSIL, unusable));
    }

    /** At most one anomaly for the shares of an area; an unusable value is reported rather than a missing one. */
    @ParameterizedTest(name = "{0}, {1}, {2}, {3}, {4}: {5}")
    @CsvSource({
        "a, 21, 0, 78, 1, " + HEAT_NETWORK + ", a",
        "0, b, 0, 78, 1, " + ELECTRIC + ", b",
        "0, 21, c, 78, 1, " + BIOGENIC + ", c",
        "0, 21, 0, d, 1, " + FOSSIL + ", d",
        "0, 21, 0, 78, e, " + UNKNOWN + ", e",
        "0, 21, c, d, e, " + BIOGENIC + ", c",
        ", , , 101, , " + FOSSIL + ", 101",
        "-1, 101, 0, 0, 0, " + HEAT_NETWORK + ", -1"
    })
    void given_unusable_shares_when_read_then_only_the_first_one_is_reported(
            String heatNetwork,
            String electric,
            String biogenic,
            String fossil,
            String unknown,
            String firstUnusable,
            String rawValue) {
        BuildingCheckReading result = read(member(KEY_1, heatNetwork, electric, biogenic, fossil, unknown));

        assertHasNoInformation(result, KEY_1);
        assertThat(result.anomalies()).containsExactly(new SourceAnomaly(KEY_1, firstUnusable, rawValue));
    }

    // --- invalid geometries and the order of the anomalies ---

    /** The geometry is repaired at storage, not here (ADR-0005). */
    @Test
    void given_an_invalid_geometry_when_read_then_the_area_keeps_its_shares_and_geometry_and_is_reported()
            throws ParseException {
        BuildingCheckReading result =
                read(withGeometryOf(member(KEY_1, "35", "21", "4", "30", "10"), TARGET_INVALID_RING));

        assertThat(result.areas()).hasSize(1);
        ImportedBuildingCheckArea invalid = result.areas().getFirst();
        assertThat(invalid.area()).isEqualTo(area(KEY_1, 35, 21, 4, 30, 10));
        assertThat(decoded(invalid).isValid()).as("passed on unrepaired").isFalse();
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly(KEY_1, SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION));
    }

    @Test
    void given_anomalies_of_every_kind_when_read_then_they_are_ordered_by_key_and_shares_before_geometry() {
        BuildingCheckReading result = read(
                member(KEY_3, "0", "21", "0", "abc", "1"),
                withGeometryOf(member(KEY_2, "0", "21", "0", "77", "1"), TARGET_INVALID_RING),
                member(KEY_1, "0", null, "0", "78", "1"));

        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly(KEY_1, ELECTRIC, SourceAnomaly.MISSING),
                        new SourceAnomaly(KEY_2, SUM_FIELD, "99"),
                        new SourceAnomaly(KEY_2, SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION),
                        new SourceAnomaly(KEY_3, FOSSIL, "abc"));
    }

    // --- failures, AC4 ---

    @ParameterizedTest(name = "{0} announced instead of 2")
    @ValueSource(strings = {"1", "3"})
    void given_a_hits_count_other_than_the_number_of_features_when_read_then_it_fails_and_names_the_layer(
            String announced) throws IOException {
        assertReadingFailsWith(sourceAnswering(servingWithCount(TWO_AREAS, announced)), LAYER);
    }

    @Test
    void given_an_empty_layer_when_read_then_it_fails_and_names_the_layer() throws IOException {
        assertReadingFailsWith(sourceServing(List.of()), LAYER);
    }

    @Test
    void given_a_duplicate_key_when_read_then_it_fails_and_names_key_and_layer() throws IOException {
        assertReadingFailsWith(sourceServing(List.of(TWO_AREAS.getFirst(), TWO_AREAS.getFirst())), KEY_1, LAYER);
    }

    @Test
    void given_an_area_without_geometry_when_read_then_it_fails_and_names_the_area() throws IOException {
        assertReadingFailsWith(
                sourceServing(List.of(TWO_AREAS.getFirst(), withoutGeometry(TWO_AREAS.getLast()))),
                "area " + KEY_2 + " has no polygon geometry");
    }

    @ParameterizedTest(name = "hits request: {0}")
    @ValueSource(booleans = {true, false})
    void given_http_500_for_one_of_the_two_requests_when_read_then_it_fails(boolean hitsRequest) throws IOException {
        Function<StubRequest, StubResponse> complete = serving(TWO_AREAS);

        assertReadingFailsWith(
                sourceAnswering(request -> HamburgWfsFixtures.isHits(request) == hitsRequest
                        ? StubResponse.status(500, "Internal Server Error")
                        : complete.apply(request)),
                "500");
    }

    // --- constructor ---

    @Test
    void given_a_null_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HamburgHeatingMixSource(null, parser(), EXACT));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        HamburgWfsClient client = new HamburgWfsClient(HamburgWfsSettings.defaults(), WfsStubServer.httpClient());

        assertThatNullPointerException().isThrownBy(() -> new HamburgHeatingMixSource(client, null, EXACT));
    }

    @Test
    void given_a_null_tolerance_when_created_then_it_fails() {
        HamburgWfsClient client = new HamburgWfsClient(HamburgWfsSettings.defaults(), WfsStubServer.httpClient());

        assertThatNullPointerException().isThrownBy(() -> new HamburgHeatingMixSource(client, parser(), null));
    }

    // --- stub service and test data ---

    private BuildingCheckReading read(String... members) {
        return BuildingCheckReading.of(sourceServing(List.of(members)));
    }

    private BuildingCheckReading readWithTolerance(double tolerance, String... members) {
        return BuildingCheckReading.of(sourceAnswering(serving(List.of(members)), new ShareSumTolerance(tolerance)));
    }

    private HamburgHeatingMixSource sourceServing(List<String> members) {
        return sourceAnswering(serving(members));
    }

    private HamburgHeatingMixSource sourceAnswering(Function<StubRequest, StubResponse> responder) {
        return sourceAnswering(responder, EXACT);
    }

    /** Wired from the constants of the source, like the import application does. */
    private HamburgHeatingMixSource sourceAnswering(
            Function<StubRequest, StubResponse> responder, ShareSumTolerance tolerance) {
        stub = WfsStubServer.start(responder);
        HamburgWfsClient client = new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), Duration.ofSeconds(5), downloadDirectory),
                WfsStubServer.httpClient(),
                HamburgHeatingMixSource.TYPE_NAME,
                HamburgHeatingMixSource.PROPERTY_NAMES);
        return new HamburgHeatingMixSource(client, parser(), tolerance);
    }

    private static WfsFeatureParser parser() {
        return new WfsFeatureParser(
                HamburgHeatingMixSource.SOURCE_NAMESPACE,
                HamburgHeatingMixSource.AREA_KEY,
                HamburgHeatingMixSource.GEOMETRY,
                HamburgHeatingMixSource.SOURCE_SRID);
    }

    private static BuildingCheckArea area(
            String areaKey, int heatNetwork, int electric, int biogenic, int fossil, int unknown) {
        return area(areaKey, Optional.of(new HeatingShares(heatNetwork, electric, biogenic, fossil, unknown)));
    }

    private static BuildingCheckArea area(String areaKey, Optional<HeatingShares> shares) {
        return new BuildingCheckArea(City.HAMBURG, new SourceReference("DS-HH-01", areaKey), new HeatingMix(shares));
    }

    private static void assertHasNoInformation(BuildingCheckReading result, String areaKey) {
        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(area(areaKey, Optional.empty()));
    }

    /** The reading fails, hands nothing over and leaves no temporary file. */
    private void assertReadingFailsWith(HamburgHeatingMixSource source, String... messageParts) throws IOException {
        List<List<ImportedBuildingCheckArea>> batches = new ArrayList<>();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batches::add))
                .satisfies(failure -> assertThat(failure.getMessage()).contains(messageParts));
        assertThat(batches).isEmpty();
        assertDownloadDirectoryIsEmpty();
    }

    private void assertDownloadDirectoryIsEmpty() throws IOException {
        try (Stream<Path> files = Files.list(downloadDirectory)) {
            assertThat(files).isEmpty();
        }
    }

    private static Geometry decoded(ImportedBuildingCheckArea imported) throws ParseException {
        return new WKBReader().read(imported.geometry().wkb());
    }
}
