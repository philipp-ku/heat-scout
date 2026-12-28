package de.myheatplan.adapters.importing.berlin;

import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.ABOVE_45;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.COLLAPSED_AREA;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.FROM_25_TO_30;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.FROM_30_TO_35;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.FROM_35_TO_40;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.FROM_40_TO_45;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.TOO_FEW_POINTS;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.TYPE_NAME;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.UP_TO_25;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.WATER;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.WATER_AREA;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.member;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.memberWithoutValue;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.page;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.recordedMember;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.recordedResponse;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.serving;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.waterMember;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.withCollapsedGeometry;
import static de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures.withoutGeometry;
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
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYield;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYieldClass;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedBuildingCheckArea;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/** Reads the areas of the Berlin ground-source yield layer (#144, US-307, DS-BER-05). */
class BerlinGroundSourceYieldSourceTest {

    private static final String LAYER = "lb_geopot_2400100_fl";
    private static final String VALUE = "entzug";
    private static final int BOREHOLE_DEPTH_METRES = 100;
    private static final int OPERATING_HOURS_PER_YEAR = 2400;
    private static final int PAGE_SIZE = 2;

    private WfsStubServer stub;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    // --- description and constants match docs/data-sources.md and the service, AC1 ---

    @Test
    void given_the_description_then_it_names_the_source_and_the_data_set() {
        assertThat(BerlinGroundSourceYieldSource.SOURCE_ID).isEqualTo("DS-BER-05");
        assertThat(BerlinGroundSourceYieldSource.DESCRIPTION.sourceId()).isEqualTo("DS-BER-05");
        assertThat(BerlinGroundSourceYieldSource.DESCRIPTION.dataSet()).isEqualTo(DataSet.GROUND_SOURCE_YIELD);
    }

    @Test
    void given_the_description_then_license_and_voluntary_attribution_match_the_ds_ber_05_entry_in_the_data_sources() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-BER-05");

        assertThat(documented.licenseId()).as("documented license id").isEqualTo("dl-de/zero-2-0");
        assertThat(documented.licenseUrl())
                .as("documented license url")
                .isEqualTo(URI.create("https://www.govdata.de/dl-de/zero-2-0"));
        assertThat(documented.attributionText())
                .as("documented attribution")
                .contains("Geoportal Berlin / Geothermisches Potenzial (Umweltatlas)");
        assertThat(BerlinGroundSourceYieldSource.DESCRIPTION.license().id()).isEqualTo(documented.licenseId());
        assertThat(BerlinGroundSourceYieldSource.DESCRIPTION.license().url()).isEqualTo(documented.licenseUrl());
        assertThat(BerlinGroundSourceYieldSource.DESCRIPTION.license().name()).isEqualTo(documented.licenseName());
        assertThat(BerlinGroundSourceYieldSource.DESCRIPTION.attributionText()).isEqualTo(documented.attributionText());
    }

    @Test
    void given_the_constants_then_they_name_the_namespace_key_geometry_and_crs_of_the_service() {
        assertThat(BerlinGroundSourceYieldSource.SOURCE_NAMESPACE).isEqualTo("ua_geothermisches_potenzial");
        assertThat(BerlinGroundSourceYieldSource.AREA_KEY).isEqualTo("id");
        assertThat(BerlinGroundSourceYieldSource.GEOMETRY).isEqualTo("geom");
        assertThat(BerlinGroundSourceYieldSource.SOURCE_SRID).isEqualTo(25833);
    }

    // --- every area with depth, operating time, class and geometry, AC2 ---

    /** Every class that occurs in the layer, the real area without a value and a real invalid geometry. */
    @Test
    void given_the_recorded_response_when_read_then_each_area_becomes_a_berlin_area_and_only_real_gaps_are_reported() {
        BuildingCheckReading result =
                BuildingCheckReading.of(sourceAnswering(request -> StubResponse.ok(recordedResponse())));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactlyInAnyOrder(
                        area("5", GroundSourceYieldClass.FROM_30_TO_35),
                        area("27", GroundSourceYieldClass.FROM_35_TO_40),
                        area("93", GroundSourceYieldClass.UP_TO_25),
                        area("128", GroundSourceYieldClass.FROM_25_TO_30),
                        area(COLLAPSED_AREA, GroundSourceYieldClass.FROM_30_TO_35),
                        areaWithoutClass("689"));
        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly(COLLAPSED_AREA, SourceAnomaly.GEOMETRY_FIELD, TOO_FEW_POINTS),
                        new SourceAnomaly("689", VALUE, SourceAnomaly.MISSING));
    }

    @Test
    void given_the_classes_that_occur_only_in_other_layers_when_read_then_they_are_known_as_well() {
        BuildingCheckReading result =
                BuildingCheckReading.of(sourceServing(List.of(member("101", FROM_40_TO_45), member("102", ABOVE_45))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        area("101", GroundSourceYieldClass.FROM_40_TO_45),
                        area("102", GroundSourceYieldClass.ABOVE_45));
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_an_area_with_a_hole_when_read_then_it_is_kept_as_2d_wkb_in_25833() throws ParseException {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(recordedMember("128"))));

        assertThat(result.areas()).hasSize(1);
        ImportedBuildingCheckArea imported = result.areas().getFirst();
        assertThat(imported.geometry().srid()).isEqualTo(25833);
        Geometry geometry = decoded(imported);
        assertThat(geometry).isInstanceOf(MultiPolygon.class);
        assertThat(geometry.getNumGeometries()).isEqualTo(1);
        assertThat(((Polygon) geometry.getGeometryN(0)).getNumInteriorRing()).isEqualTo(1);
        assertThat(geometry.getCoordinate().getX()).isEqualTo(375900.0);
        assertThat(geometry.getCoordinate().getY()).isEqualTo(5814250.0);
        assertThat(geometry.getCoordinate().getZ()).isNaN();
    }

    @Test
    void given_an_unsorted_layer_when_read_then_the_areas_are_sorted_by_key() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(member("103", UP_TO_25), member("101", FROM_25_TO_30), member("102", FROM_35_TO_40))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        area("101", GroundSourceYieldClass.FROM_25_TO_30),
                        area("102", GroundSourceYieldClass.FROM_35_TO_40),
                        area("103", GroundSourceYieldClass.UP_TO_25));
    }

    // --- requests and pages ---

    @Test
    void given_the_layer_when_read_then_only_key_value_and_geometry_are_requested_sorted_by_the_key() {
        sourceServing(twoAreas()).read(batch -> {});

        assertThat(stub.requests()).singleElement().satisfies(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo(TYPE_NAME);
            assertThat(request.parameter("PROPERTYNAME").split(",")).containsExactlyInAnyOrder("id", VALUE, "geom");
            assertThat(request.parameter("SORTBY")).isEqualTo("id ASC");
        });
    }

    @Test
    void given_a_layer_with_several_pages_when_read_then_the_areas_of_all_pages_are_contained_once() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(
                member("101", UP_TO_25),
                member("102", FROM_25_TO_30),
                member("103", FROM_30_TO_35),
                member("104", FROM_35_TO_40),
                member("105", UP_TO_25))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        area("101", GroundSourceYieldClass.UP_TO_25),
                        area("102", GroundSourceYieldClass.FROM_25_TO_30),
                        area("103", GroundSourceYieldClass.FROM_30_TO_35),
                        area("104", GroundSourceYieldClass.FROM_35_TO_40),
                        area("105", GroundSourceYieldClass.UP_TO_25));
        assertThat(stub.requests()).extracting(StubRequest::startIndex).containsExactly(0, 2, 4);
    }

    // --- water, unlisted and absent values, AC3 ---

    @Test
    void given_water_when_read_then_the_area_has_no_class_and_nothing_is_reported() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(waterMember())));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(areaWithoutClass(WATER_AREA));
        assertThat(result.anomalies()).isEmpty();
    }

    /** The first text is a class of the service in another notation, which is not guessed. */
    @ParameterizedTest(name = "value \"{0}\"")
    @ValueSource(strings = {">= 30 - 35", ">30-35", "> 50", "gewässer"})
    void given_an_unlisted_value_when_read_then_the_area_has_no_class_and_the_raw_value_is_reported(String unlisted) {
        BuildingCheckReading result =
                BuildingCheckReading.of(sourceServing(List.of(member("101", unlisted), member("102", FROM_30_TO_35))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(areaWithoutClass("101"), area("102", GroundSourceYieldClass.FROM_30_TO_35));
        assertThat(result.anomalies()).containsExactly(new SourceAnomaly("101", VALUE, unlisted));
    }

    @Test
    void given_an_absent_value_when_read_then_the_area_has_no_class_and_is_reported_as_missing() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(memberWithoutValue("101"))));

        assertThat(result.areas()).extracting(ImportedBuildingCheckArea::area).containsExactly(areaWithoutClass("101"));
        assertThat(result.anomalies()).containsExactly(new SourceAnomaly("101", VALUE, SourceAnomaly.MISSING));
    }

    @ParameterizedTest(name = "value \"{0}\"")
    @ValueSource(strings = {"", "  "})
    void given_a_blank_value_when_read_then_the_area_has_no_class_and_is_reported_as_missing(String blank) {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(member("101", blank))));

        assertThat(result.areas()).extracting(ImportedBuildingCheckArea::area).containsExactly(areaWithoutClass("101"));
        assertThat(result.anomalies()).containsExactly(new SourceAnomaly("101", VALUE, SourceAnomaly.MISSING));
    }

    // --- invalid geometries and the order of the anomalies ---

    /** Nine real areas have a ring that encloses nothing; it is repaired at storage, not here (ADR-0005). */
    @Test
    void given_a_real_collapsed_ring_when_read_then_the_area_keeps_its_class_and_geometry_and_is_reported()
            throws ParseException {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(recordedMember(COLLAPSED_AREA))));

        assertThat(result.areas()).hasSize(1);
        ImportedBuildingCheckArea collapsed = result.areas().getFirst();
        assertThat(collapsed.area()).isEqualTo(area(COLLAPSED_AREA, GroundSourceYieldClass.FROM_30_TO_35));
        assertThat(decoded(collapsed).getNumPoints()).as("points, unrepaired").isEqualTo(5);
        assertThat(decoded(collapsed).isValid()).as("passed on unrepaired").isFalse();
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly(COLLAPSED_AREA, SourceAnomaly.GEOMETRY_FIELD, TOO_FEW_POINTS));
    }

    @Test
    void given_anomalies_of_every_kind_when_read_then_they_are_ordered_by_key_and_value_before_geometry() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(
                member("103", "abc"),
                withCollapsedGeometry(memberWithoutValue("102")),
                withCollapsedGeometry(member("101", WATER)))));

        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly("101", SourceAnomaly.GEOMETRY_FIELD, TOO_FEW_POINTS),
                        new SourceAnomaly("102", VALUE, SourceAnomaly.MISSING),
                        new SourceAnomaly("102", SourceAnomaly.GEOMETRY_FIELD, TOO_FEW_POINTS),
                        new SourceAnomaly("103", VALUE, "abc"));
    }

    // --- failures, AC4 ---

    @Test
    void given_an_empty_layer_when_read_then_it_fails_and_names_the_layer() {
        assertReadingFailsWith(sourceServing(List.of()), LAYER);
    }

    @Test
    void given_a_duplicate_key_on_two_pages_when_read_then_it_fails_and_names_key_and_layer() {
        assertReadingFailsWith(
                sourceServing(List.of(member("101", UP_TO_25), member("102", UP_TO_25), member("102", UP_TO_25))),
                "102",
                LAYER);
    }

    @Test
    void given_an_area_without_geometry_when_read_then_it_fails_and_names_the_area() {
        assertReadingFailsWith(
                sourceServing(List.of(withoutGeometry(member("101", UP_TO_25)))), "area 101 has no polygon geometry");
    }

    @Test
    void given_http_500_when_read_then_it_fails_without_a_result() {
        assertReadingFailsWith(sourceAnswering(request -> StubResponse.status(500, "Internal Server Error")), "500");
    }

    @Test
    void given_fewer_areas_than_announced_when_read_then_it_fails_and_names_the_layer() {
        assertReadingFailsWith(
                sourceAnswering(
                        request -> StubResponse.ok(page(3, request.startIndex() == 0 ? twoAreas() : List.of()))),
                TYPE_NAME);
    }

    // --- constructor ---

    @Test
    void given_a_null_client_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() ->
                        new BerlinGroundSourceYieldSource(null, parser(), new BerlinGroundSourceYieldValueMapper()));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BerlinGroundSourceYieldSource(
                        unconnectedClient(), null, new BerlinGroundSourceYieldValueMapper()));
    }

    @Test
    void given_a_null_mapper_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BerlinGroundSourceYieldSource(unconnectedClient(), parser(), null));
    }

    // --- stub service and test data ---

    private BerlinGroundSourceYieldSource sourceServing(List<String> members) {
        return sourceAnswering(serving(members));
    }

    /** Wired from the constants of the source, like the import application does. */
    private BerlinGroundSourceYieldSource sourceAnswering(Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        BerlinWfsClient client = new BerlinWfsClient(
                new BerlinWfsSettings(stub.baseUrl(), PAGE_SIZE, Duration.ofSeconds(5)),
                WfsStubServer.httpClient(),
                BerlinGroundSourceYieldSource.AREA_KEY);
        return new BerlinGroundSourceYieldSource(client, parser(), new BerlinGroundSourceYieldValueMapper());
    }

    private static List<String> twoAreas() {
        return List.of(member("101", FROM_30_TO_35), member("102", FROM_35_TO_40));
    }

    private static void assertReadingFailsWith(BerlinGroundSourceYieldSource source, String... messageParts) {
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .satisfies(exception -> assertThat(exception).hasMessageContainingAll(messageParts));
    }

    private static BerlinWfsClient unconnectedClient() {
        return new BerlinWfsClient(BerlinWfsSettings.defaults(), WfsStubServer.httpClient());
    }

    private static WfsFeatureParser parser() {
        return new WfsFeatureParser(
                BerlinGroundSourceYieldSource.SOURCE_NAMESPACE,
                BerlinGroundSourceYieldSource.AREA_KEY,
                BerlinGroundSourceYieldSource.GEOMETRY,
                BerlinGroundSourceYieldSource.SOURCE_SRID);
    }

    private static BuildingCheckArea area(String areaKey, GroundSourceYieldClass yieldClass) {
        return area(areaKey, Optional.of(yieldClass));
    }

    private static BuildingCheckArea areaWithoutClass(String areaKey) {
        return area(areaKey, Optional.empty());
    }

    private static BuildingCheckArea area(String areaKey, Optional<GroundSourceYieldClass> yieldClass) {
        return new BuildingCheckArea(
                City.BERLIN,
                new SourceReference("DS-BER-05", areaKey),
                new GroundSourceYield(yieldClass, BOREHOLE_DEPTH_METRES, OPERATING_HOURS_PER_YEAR));
    }

    private static Geometry decoded(ImportedBuildingCheckArea imported) throws ParseException {
        return new WKBReader().read(imported.geometry().wkb());
    }
}
