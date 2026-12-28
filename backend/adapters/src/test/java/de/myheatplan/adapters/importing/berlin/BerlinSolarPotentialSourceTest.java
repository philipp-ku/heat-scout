package de.myheatplan.adapters.importing.berlin;

import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.SELF_INTERSECTION;
import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.THREE_BUILDINGS;
import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.TYPE_NAME;
import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.load;
import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.member;
import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.page;
import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.serving;
import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.servingOnlyTheFirstPage;
import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.withInvalidGeometry;
import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.withValue;
import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.withoutGeometry;
import static de.myheatplan.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures.withoutValue;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/**
 * Reads the solar potential of the Berlin buildings page by page against a local stub that serves recorded GML (#146,
 * US-306, DS-BER-04). How single values are mapped is covered by {@link BerlinSolarPotentialValueMapperTest}.
 */
class BerlinSolarPotentialSourceTest {

    private static final int PAGE_SIZE = 2;
    private static final String LAYER = "c_gebaeude";
    private static final String ATTRIBUTION = "Geoportal Berlin / Solarpotenzial - Solarrechner (Umweltatlas)";
    private static final List<String> THREE_MEMBERS = List.of(member("101"), member("102"), member("103"));

    private WfsStubServer stub;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    // --- description and constants match docs/data-sources.md and the service ---

    @Test
    void given_the_description_then_it_names_the_source_and_the_data_set() {
        assertThat(BerlinSolarPotentialSource.SOURCE_ID).isEqualTo("DS-BER-04");
        assertThat(BerlinSolarPotentialSource.DESCRIPTION.sourceId()).isEqualTo("DS-BER-04");
        assertThat(BerlinSolarPotentialSource.DESCRIPTION.dataSet()).isEqualTo(DataSet.SOLAR_POTENTIAL);
    }

    @Test
    void given_the_description_then_its_license_matches_the_ds_ber_04_entry_in_the_data_sources() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-BER-04");

        assertThat(documented.licenseId()).as("documented license id").isEqualTo("dl-de/zero-2-0");
        assertThat(BerlinSolarPotentialSource.DESCRIPTION.license().id()).isEqualTo(documented.licenseId());
        assertThat(BerlinSolarPotentialSource.DESCRIPTION.license().name()).isEqualTo(documented.licenseName());
        assertThat(BerlinSolarPotentialSource.DESCRIPTION.license().url()).isEqualTo(documented.licenseUrl());
    }

    /** The license requires no credit; the voluntary one was decided by the developer on 2026-12-25. */
    @Test
    void given_the_description_then_it_carries_the_voluntary_credit() {
        assertThat(BerlinSolarPotentialSource.DESCRIPTION.attributionText()).contains(ATTRIBUTION);
    }

    @Test
    void given_the_constants_then_they_name_the_namespace_key_geometry_and_crs_of_the_service() {
        assertThat(BerlinSolarPotentialSource.SOURCE_NAMESPACE).isEqualTo("ua_solarpotenzial_solarrechner");
        assertThat(BerlinSolarPotentialSource.AREA_KEY).isEqualTo("id");
        assertThat(BerlinSolarPotentialSource.GEOMETRY).isEqualTo("geom");
        assertThat(BerlinSolarPotentialSource.SOURCE_SRID).isEqualTo(25833);
    }

    // --- buildings become areas with their value, #146 criteria 1, 2 and 3 ---

    @Test
    void given_the_recorded_buildings_when_read_then_each_becomes_a_berlin_area_with_its_solar_potential() {
        BuildingCheckReading result =
                BuildingCheckReading.of(sourceAnswering(request -> StubResponse.ok(load(THREE_BUILDINGS))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactlyInAnyOrder(
                        building(
                                "1",
                                Optional.of(new SolarCapacity(40.0, Optional.of(252.0))),
                                false,
                                "52.50461641553436,%2013.611919809608327"),
                        building(
                                "187",
                                Optional.of(new SolarCapacity(0.0, Optional.of(6.0))),
                                false,
                                "52.5570496280007,%2013.35522321683048"),
                        building("16271", Optional.empty(), true, "52.52866097816394,%2013.39621742708402"));
        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly("16271", "anzahl_standardmodule", "-1"),
                        new SourceAnomaly("16271", "potenzielle_leistung", "-0.4"));
    }

    @Test
    void given_a_building_when_read_then_its_geometry_is_kept_as_2d_wkb_in_25833() throws ParseException {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(member("101"))));

        assertThat(result.areas()).hasSize(1);
        ImportedBuildingCheckArea imported = result.areas().getFirst();
        assertThat(imported.geometry().srid()).isEqualTo(25833);
        Geometry geometry = decoded(imported);
        assertThat(geometry).isInstanceOf(MultiPolygon.class);
        assertThat(geometry.getCoordinates()).hasSize(7).startsWith(new Coordinate(405791.966, 5818070.466));
        assertThat(geometry.getCoordinate().getZ()).isNaN();
    }

    // --- pages and batches, #146 criterion 4 ---

    @Test
    void given_two_pages_when_read_then_each_is_handed_over_as_one_batch_before_the_next_page_is_requested() {
        BerlinSolarPotentialSource source = sourceServing(THREE_MEMBERS);
        List<List<String>> batches = new ArrayList<>();
        List<Integer> requestsAtHandOver = new ArrayList<>();

        source.read(batch -> {
            batches.add(keysOf(batch));
            requestsAtHandOver.add(stub.requests().size());
        });

        assertThat(batches).containsExactly(List.of("101", "102"), List.of("103"));
        assertThat(requestsAtHandOver).containsExactly(1, 2);
    }

    @Test
    void given_two_pages_when_read_then_only_the_needed_attributes_are_requested_sorted_by_id() {
        sourceServing(THREE_MEMBERS).read(batch -> {});

        assertThat(stub.requests()).extracting(StubRequest::startIndex).containsExactly(0, 2);
        assertThat(stub.requests()).allSatisfy(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo(TYPE_NAME);
            assertThat(request.parameter("SORTBY")).isEqualTo("id ASC");
            assertThat(request.parameter("COUNT")).isEqualTo(String.valueOf(PAGE_SIZE));
            assertThat(request.parameter("PROPERTYNAME").split(","))
                    .containsExactlyInAnyOrder(
                            "id",
                            "geeignete_flaeche",
                            "anzahl_standardmodule",
                            "potenzielle_leistung",
                            "ist_denkmal",
                            "solarrechner_link",
                            "geom");
        });
    }

    // --- anomalies, #146 criterion 3 ---

    @Test
    void given_anomalies_on_several_pages_when_read_then_all_are_returned_in_page_order_and_no_building_is_skipped() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(List.of(
                withValue(member("101"), "ist_denkmal", "vielleicht"),
                withoutValue(member("102"), "geeignete_flaeche"),
                withValue(member("103"), "solarrechner_link", "https://example.org/"))));

        assertThat(keysOf(result.areas())).containsExactly("101", "102", "103");
        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly("101", "ist_denkmal", "vielleicht"),
                        new SourceAnomaly("102", "geeignete_flaeche", SourceAnomaly.MISSING),
                        new SourceAnomaly("103", "solarrechner_link", "https://example.org/"));
    }

    @Test
    void given_an_empty_element_when_read_then_it_is_reported_as_missing() {
        BuildingCheckReading result =
                BuildingCheckReading.of(sourceServing(List.of(withValue(member("101"), "potenzielle_leistung", ""))));

        assertThat(result.areas()).hasSize(1);
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly("101", "potenzielle_leistung", SourceAnomaly.MISSING));
    }

    @Test
    void given_an_invalid_geometry_when_read_then_the_building_keeps_value_and_geometry_and_is_reported()
            throws ParseException {
        BuildingCheckReading result =
                BuildingCheckReading.of(sourceServing(List.of(withInvalidGeometry(member("101")))));

        assertThat(result.areas()).hasSize(1);
        ImportedBuildingCheckArea invalid = result.areas().getFirst();
        assertThat(invalid.area().fact().hasValue()).isTrue();
        assertThat(decoded(invalid).isValid()).as("passed on unrepaired").isFalse();
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly("101", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION));
    }

    // --- failures ---

    @Test
    void given_a_building_without_geometry_when_read_then_it_fails_and_names_the_building() {
        BerlinSolarPotentialSource source = sourceServing(List.of(member("101"), withoutGeometry(member("102"))));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining("area 102 has no polygon geometry");
    }

    @Test
    void given_a_duplicate_id_in_a_page_when_read_then_it_fails_names_id_and_layer_and_hands_over_nothing() {
        BerlinSolarPotentialSource source = sourceServing(List.of(member("101"), member("101"), member("102")));
        List<List<ImportedBuildingCheckArea>> batches = new ArrayList<>();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batches::add))
                .withMessageContaining("101")
                .withMessageContaining(LAYER);
        assertThat(batches).isEmpty();
    }

    @Test
    void given_a_duplicate_id_on_two_pages_when_read_then_it_fails_and_the_second_page_is_not_handed_over() {
        BerlinSolarPotentialSource source = sourceServing(List.of(member("101"), member("102"), member("102")));
        List<List<String>> batches = new ArrayList<>();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> batches.add(keysOf(batch))))
                .withMessageContaining("102")
                .withMessageContaining(LAYER);
        assertThat(batches).containsExactly(List.of("101", "102"));
    }

    @Test
    void given_an_empty_layer_when_read_then_it_fails_and_names_the_layer() {
        BerlinSolarPotentialSource source = sourceServing(List.of());

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining(LAYER);
    }

    @Test
    void given_http_500_for_the_second_page_when_read_then_it_fails_after_the_first_batch() {
        BerlinSolarPotentialSource source = sourceAnswering(servingOnlyTheFirstPage(THREE_MEMBERS));
        List<List<String>> batches = new ArrayList<>();

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> batches.add(keysOf(batch))))
                .withMessageContaining("500");
        assertThat(batches).containsExactly(List.of("101", "102"));
    }

    @Test
    void given_fewer_buildings_than_announced_when_read_then_it_fails() {
        BerlinSolarPotentialSource source = sourceAnswering(request ->
                StubResponse.ok(page(3, request.startIndex() == 0 ? THREE_MEMBERS.subList(0, 2) : List.of())));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining(TYPE_NAME);
    }

    @Test
    void given_the_consumer_fails_when_read_then_its_exception_propagates_and_no_further_page_is_requested() {
        BerlinSolarPotentialSource source = sourceServing(THREE_MEMBERS);
        IllegalStateException failure = new IllegalStateException("insert failed");

        assertThatThrownBy(() -> source.read(batch -> {
                    throw failure;
                }))
                .isSameAs(failure);
        assertThat(stub.requests()).hasSize(1);
    }

    // --- constructor ---

    @Test
    void given_a_null_client_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(
                        () -> new BerlinSolarPotentialSource(null, parser(), new BerlinSolarPotentialValueMapper()));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BerlinSolarPotentialSource(
                        unconnectedClient(), null, new BerlinSolarPotentialValueMapper()));
    }

    @Test
    void given_a_null_mapper_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BerlinSolarPotentialSource(unconnectedClient(), parser(), null));
    }

    // --- stub service and test data ---

    private BerlinSolarPotentialSource sourceServing(List<String> members) {
        return sourceAnswering(serving(members));
    }

    /** Wired from the constants of the source, like the import application does. */
    private BerlinSolarPotentialSource sourceAnswering(Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        BerlinWfsClient client = new BerlinWfsClient(
                new BerlinWfsSettings(stub.baseUrl(), PAGE_SIZE, Duration.ofSeconds(5)),
                WfsStubServer.httpClient(),
                BerlinSolarPotentialSource.AREA_KEY);
        return new BerlinSolarPotentialSource(client, parser(), new BerlinSolarPotentialValueMapper());
    }

    private static BerlinWfsClient unconnectedClient() {
        return new BerlinWfsClient(BerlinWfsSettings.defaults(), WfsStubServer.httpClient());
    }

    private static WfsFeatureParser parser() {
        return new WfsFeatureParser(
                BerlinSolarPotentialSource.SOURCE_NAMESPACE,
                BerlinSolarPotentialSource.AREA_KEY,
                BerlinSolarPotentialSource.GEOMETRY,
                BerlinSolarPotentialSource.SOURCE_SRID);
    }

    private static BuildingCheckArea building(
            String id, Optional<SolarCapacity> capacity, boolean monument, String encodedCoordinates) {
        URI calculatorUrl = URI.create("https://solarrechner.berlin.de/solarrechner?g=" + encodedCoordinates);
        return new BuildingCheckArea(
                City.BERLIN,
                new SourceReference("DS-BER-04", id),
                new SolarPotential(capacity, Optional.of(monument), Optional.of(calculatorUrl), Optional.empty()));
    }

    private static List<String> keysOf(List<ImportedBuildingCheckArea> batch) {
        return batch.stream()
                .map(imported -> imported.area().sourceRef().areaKey())
                .toList();
    }

    private static Geometry decoded(ImportedBuildingCheckArea imported) throws ParseException {
        return new WKBReader().read(imported.geometry().wkb());
    }
}
