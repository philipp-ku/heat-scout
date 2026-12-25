package de.heatscout.adapters.importing.berlin;

import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.ALL_BOREHOLES_SUPERVISED_AND_MONITORED;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.FIRST_BOREHOLE_SUPERVISED;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.INVALID_GEOMETRY;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.NOT_PERMITTED;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.NO_FURTHER_MEASURES;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.SELF_INTERSECTION;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.TYPE_NAME;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.WATER;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.member;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.memberWithoutValue;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.page;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.recordedMember;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.recordedResponse;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.serving;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.withGeometry;
import static de.heatscout.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures.withoutGeometry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.heatscout.adapters.importing.DataSourcesDocument;
import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.adapters.importing.wfs.WfsStubServer;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckArea;
import de.heatscout.domain.shared.buildingcheck.GeothermalPermission;
import de.heatscout.domain.shared.buildingcheck.GeothermalPermissionType;
import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.domain.shared.heatsupply.SourceReference;
import de.heatscout.usecases.importing.BuildingCheckReadResult;
import de.heatscout.usecases.importing.DataSet;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import de.heatscout.usecases.importing.ImportedBuildingCheckArea;
import de.heatscout.usecases.importing.SourceAnomaly;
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

/** Reads the areas of the Berlin geothermal permission layer (#113, US-305, DS-BER-03). */
class BerlinGeothermalPermissionSourceTest {

    private static final String LAYER = "b_geologie_rupelton_fl";
    private static final String VALUE = "typ";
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
        assertThat(BerlinGeothermalPermissionSource.SOURCE_ID).isEqualTo("DS-BER-03");
        assertThat(BerlinGeothermalPermissionSource.DESCRIPTION.sourceId()).isEqualTo("DS-BER-03");
        assertThat(BerlinGeothermalPermissionSource.DESCRIPTION.dataSet()).isEqualTo(DataSet.GEOTHERMAL_PERMISSION);
    }

    @Test
    void given_the_description_then_license_and_voluntary_attribution_match_the_ds_ber_03_entry_in_the_data_sources() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-BER-03");

        assertThat(documented.licenseId()).as("documented license id").isEqualTo("dl-de/zero-2-0");
        assertThat(documented.licenseUrl())
                .as("documented license url")
                .isEqualTo(URI.create("https://www.govdata.de/dl-de/zero-2-0"));
        assertThat(documented.attributionText())
                .as("documented attribution")
                .contains("Geoportal Berlin / Bohrtiefen der oberflächennahen Geothermie"
                        + " und Informationen zum wasserbehördlichen Vollzug");
        assertThat(BerlinGeothermalPermissionSource.DESCRIPTION.license().id()).isEqualTo(documented.licenseId());
        assertThat(BerlinGeothermalPermissionSource.DESCRIPTION.license().url()).isEqualTo(documented.licenseUrl());
        assertThat(BerlinGeothermalPermissionSource.DESCRIPTION.license().name())
                .isEqualTo(documented.licenseName());
        assertThat(BerlinGeothermalPermissionSource.DESCRIPTION.attributionText())
                .isEqualTo(documented.attributionText());
    }

    @Test
    void given_the_constants_then_they_name_the_namespace_key_geometry_and_crs_of_the_service() {
        assertThat(BerlinGeothermalPermissionSource.SOURCE_NAMESPACE).isEqualTo("geologie_rupelton");
        assertThat(BerlinGeothermalPermissionSource.AREA_KEY).isEqualTo("id");
        assertThat(BerlinGeothermalPermissionSource.GEOMETRY).isEqualTo("geom");
        assertThat(BerlinGeothermalPermissionSource.SOURCE_SRID).isEqualTo(25833);
    }

    // --- every area with its value and geometry, AC2 and AC6 ---

    /** All five values occur; water is a value of the source and no anomaly. */
    @Test
    void given_the_recorded_response_when_read_then_each_area_becomes_a_berlin_area_with_its_permission_type() {
        BuildingCheckReadResult result =
                sourceAnswering(request -> StubResponse.ok(recordedResponse())).read();

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactlyInAnyOrder(
                        area("7", GeothermalPermissionType.ALL_BOREHOLES_SUPERVISED_AND_MONITORED),
                        area("416", GeothermalPermissionType.FIRST_BOREHOLE_SUPERVISED),
                        area("604", GeothermalPermissionType.NOT_PERMITTED),
                        area("862", GeothermalPermissionType.WATER),
                        area("1314", GeothermalPermissionType.WATER),
                        area("1443", GeothermalPermissionType.NO_FURTHER_MEASURES));
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_an_area_with_a_hole_when_read_then_it_is_kept_as_2d_wkb_in_25833() throws ParseException {
        BuildingCheckReadResult result =
                sourceServing(List.of(recordedMember("1314"))).read();

        assertThat(result.areas()).hasSize(1);
        ImportedBuildingCheckArea imported = result.areas().getFirst();
        assertThat(imported.geometry().srid()).isEqualTo(25833);
        Geometry geometry = decoded(imported);
        assertThat(geometry).isInstanceOf(MultiPolygon.class);
        assertThat(geometry.getNumGeometries()).isEqualTo(1);
        assertThat(((Polygon) geometry.getGeometryN(0)).getNumInteriorRing()).isEqualTo(1);
        assertThat(geometry.getCoordinate().getX()).isEqualTo(398121.87689997);
        assertThat(geometry.getCoordinate().getY()).isEqualTo(5829276.10049968);
        assertThat(geometry.getCoordinate().getZ()).isNaN();
    }

    @Test
    void given_an_unsorted_layer_when_read_then_the_areas_are_sorted_by_key() {
        BuildingCheckReadResult result = sourceServing(
                        List.of(member("103", WATER), member("101", NOT_PERMITTED), member("102", NO_FURTHER_MEASURES)))
                .read();

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        area("101", GeothermalPermissionType.NOT_PERMITTED),
                        area("102", GeothermalPermissionType.NO_FURTHER_MEASURES),
                        area("103", GeothermalPermissionType.WATER));
    }

    // --- requests and pages ---

    @Test
    void given_the_layer_when_read_then_only_key_value_and_geometry_are_requested_sorted_by_the_key() {
        sourceServing(twoAreas()).read();

        assertThat(stub.requests()).singleElement().satisfies(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo(TYPE_NAME);
            assertThat(request.parameter("PROPERTYNAME").split(",")).containsExactlyInAnyOrder("id", VALUE, "geom");
            assertThat(request.parameter("SORTBY")).isEqualTo("id ASC");
        });
    }

    @Test
    void given_a_layer_with_several_pages_when_read_then_the_areas_of_all_pages_are_contained_once() {
        BuildingCheckReadResult result = sourceServing(List.of(
                        member("101", NO_FURTHER_MEASURES),
                        member("102", FIRST_BOREHOLE_SUPERVISED),
                        member("103", ALL_BOREHOLES_SUPERVISED_AND_MONITORED),
                        member("104", NOT_PERMITTED),
                        member("105", WATER)))
                .read();

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        area("101", GeothermalPermissionType.NO_FURTHER_MEASURES),
                        area("102", GeothermalPermissionType.FIRST_BOREHOLE_SUPERVISED),
                        area("103", GeothermalPermissionType.ALL_BOREHOLES_SUPERVISED_AND_MONITORED),
                        area("104", GeothermalPermissionType.NOT_PERMITTED),
                        area("105", GeothermalPermissionType.WATER));
        assertThat(stub.requests()).extracting(StubRequest::startIndex).containsExactly(0, 2, 4);
    }

    // --- unlisted and absent values, AC3 ---

    @Test
    void given_an_unlisted_value_when_read_then_it_is_missing_and_reported_with_the_raw_value() {
        BuildingCheckReadResult result = sourceServing(
                        List.of(member("101", "Erdwärmenutzung nicht zulässig"), member("102", NOT_PERMITTED)))
                .read();

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(areaWithoutValue("101"), area("102", GeothermalPermissionType.NOT_PERMITTED));
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly("101", VALUE, "Erdwärmenutzung nicht zulässig"));
    }

    /** Every area of the service has a value, so an absent one is reported, unlike in the building layers. */
    @Test
    void given_an_absent_value_when_read_then_it_is_missing_and_reported_as_missing() {
        BuildingCheckReadResult result =
                sourceServing(List.of(memberWithoutValue("101"))).read();

        assertThat(result.areas()).extracting(ImportedBuildingCheckArea::area).containsExactly(areaWithoutValue("101"));
        assertThat(result.anomalies()).containsExactly(new SourceAnomaly("101", VALUE, SourceAnomaly.MISSING));
    }

    @ParameterizedTest(name = "value \"{0}\"")
    @ValueSource(strings = {"", "  "})
    void given_a_blank_value_when_read_then_it_is_missing_and_reported_as_missing(String blank) {
        BuildingCheckReadResult result =
                sourceServing(List.of(member("101", blank))).read();

        assertThat(result.areas()).extracting(ImportedBuildingCheckArea::area).containsExactly(areaWithoutValue("101"));
        assertThat(result.anomalies()).containsExactly(new SourceAnomaly("101", VALUE, SourceAnomaly.MISSING));
    }

    // --- invalid geometries and the order of the anomalies ---

    @Test
    void given_an_invalid_geometry_when_read_then_the_area_keeps_its_value_and_geometry_and_is_reported()
            throws ParseException {
        BuildingCheckReadResult result = sourceServing(
                        List.of(withGeometry(member("820", NOT_PERMITTED), INVALID_GEOMETRY)))
                .read();

        assertThat(result.areas()).hasSize(1);
        ImportedBuildingCheckArea invalid = result.areas().getFirst();
        assertThat(invalid.area()).isEqualTo(area("820", GeothermalPermissionType.NOT_PERMITTED));
        assertThat(decoded(invalid).isValid()).as("passed on unrepaired").isFalse();
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly("820", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION));
    }

    @Test
    void given_anomalies_of_every_kind_when_read_then_they_are_ordered_by_key_and_value_before_geometry() {
        BuildingCheckReadResult result = sourceServing(List.of(
                        member("103", "abc"),
                        withGeometry(memberWithoutValue("102"), INVALID_GEOMETRY),
                        withGeometry(member("101", WATER), INVALID_GEOMETRY)))
                .read();

        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly("101", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION),
                        new SourceAnomaly("102", VALUE, SourceAnomaly.MISSING),
                        new SourceAnomaly("102", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION),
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
                sourceServing(List.of(member("101", WATER), member("102", WATER), member("102", WATER))), "102", LAYER);
    }

    @Test
    void given_an_area_without_geometry_when_read_then_it_fails_and_names_the_area() {
        assertReadingFailsWith(
                sourceServing(List.of(withoutGeometry(member("101", WATER)))), "area 101 has no polygon geometry");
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
                .isThrownBy(() -> new BerlinGeothermalPermissionSource(
                        null, parser(), new BerlinGeothermalPermissionValueMapper()));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BerlinGeothermalPermissionSource(
                        unconnectedClient(), null, new BerlinGeothermalPermissionValueMapper()));
    }

    @Test
    void given_a_null_mapper_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BerlinGeothermalPermissionSource(unconnectedClient(), parser(), null));
    }

    // --- stub service and test data ---

    private BerlinGeothermalPermissionSource sourceServing(List<String> members) {
        return sourceAnswering(serving(members));
    }

    /** Wired from the constants of the source, like the import application does. */
    private BerlinGeothermalPermissionSource sourceAnswering(Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        BerlinWfsClient client = new BerlinWfsClient(
                new BerlinWfsSettings(stub.baseUrl(), PAGE_SIZE, Duration.ofSeconds(5)),
                WfsStubServer.httpClient(),
                BerlinGeothermalPermissionSource.AREA_KEY);
        return new BerlinGeothermalPermissionSource(client, parser(), new BerlinGeothermalPermissionValueMapper());
    }

    private static List<String> twoAreas() {
        return List.of(member("101", NOT_PERMITTED), member("102", WATER));
    }

    private static void assertReadingFailsWith(BerlinGeothermalPermissionSource source, String... messageParts) {
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(source::read)
                .satisfies(exception -> assertThat(exception).hasMessageContainingAll(messageParts));
    }

    private static BerlinWfsClient unconnectedClient() {
        return new BerlinWfsClient(BerlinWfsSettings.defaults(), WfsStubServer.httpClient());
    }

    private static WfsFeatureParser parser() {
        return new WfsFeatureParser(
                BerlinGeothermalPermissionSource.SOURCE_NAMESPACE,
                BerlinGeothermalPermissionSource.AREA_KEY,
                BerlinGeothermalPermissionSource.GEOMETRY,
                BerlinGeothermalPermissionSource.SOURCE_SRID);
    }

    private static BuildingCheckArea area(String areaKey, GeothermalPermissionType type) {
        return area(areaKey, Optional.of(type));
    }

    private static BuildingCheckArea areaWithoutValue(String areaKey) {
        return area(areaKey, Optional.empty());
    }

    private static BuildingCheckArea area(String areaKey, Optional<GeothermalPermissionType> type) {
        return new BuildingCheckArea(
                City.BERLIN, new SourceReference("DS-BER-03", areaKey), new GeothermalPermission(type));
    }

    private static Geometry decoded(ImportedBuildingCheckArea imported) throws ParseException {
        return new WKBReader().read(imported.geometry().wkb());
    }
}
