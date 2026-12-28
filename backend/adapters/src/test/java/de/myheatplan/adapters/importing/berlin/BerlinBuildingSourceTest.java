package de.myheatplan.adapters.importing.berlin;

import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.AGE_THREE_BLOCKS;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.GEOMETRY_WITH_HOLE;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.INVALID_GEOMETRY;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.MULTIPART_GEOMETRY;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.SELF_INTERSECTION;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.TYPE_NAME_BUILDING_AGE;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.TYPE_NAME_BUILDING_TYPE;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.TYPE_THREE_BLOCKS;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.ageMember;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.ageMemberWithoutValue;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.agePage;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.load;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.serving;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.typeMember;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.typeMemberWithoutValue;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.typePage;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.withGeometry;
import static de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures.withoutGeometry;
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
import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckArea;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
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
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/** Reads building type and building age of the Berlin heat planning WFS (#103, US-302, DS-BER-01). */
class BerlinBuildingSourceTest {

    private static final String TYPE_VALUE = "hauptgebaeudetyp";
    private static final String AGE_VALUE = "ueberwiegendes_bj";
    private static final String TYPE_LAYER = "br_gebaeudetyp";
    private static final String AGE_LAYER = "bs_baualter";
    private static final int PAGE_SIZE = 2;

    private static final List<String> TWO_TYPES = List.of(typeMember("001001", "EFH"), typeMember("001002", "GMH"));
    private static final List<String> TWO_AGES =
            List.of(ageMember("001001", "vor1919"), ageMember("001002", "2020 und später"));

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
        assertThat(BerlinBuildingSource.SOURCE_ID).isEqualTo("DS-BER-01");
        assertThat(BerlinBuildingSource.DESCRIPTION.sourceId()).isEqualTo("DS-BER-01");
        assertThat(BerlinBuildingSource.DESCRIPTION.dataSet()).isEqualTo(DataSet.BUILDINGS);
    }

    @Test
    void given_the_description_then_license_and_required_attribution_match_the_ds_ber_01_entry_in_the_data_sources() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-BER-01");

        assertThat(documented.licenseId()).as("documented license id").isEqualTo("cc-by/4.0");
        assertThat(documented.licenseUrl())
                .as("documented license url")
                .isEqualTo(URI.create("https://creativecommons.org/licenses/by/4.0/legalcode.de"));
        assertThat(BerlinBuildingSource.DESCRIPTION.license().id()).isEqualTo(documented.licenseId());
        assertThat(BerlinBuildingSource.DESCRIPTION.license().url()).isEqualTo(documented.licenseUrl());
        assertThat(BerlinBuildingSource.DESCRIPTION.license().name()).isEqualTo(documented.licenseName());
        assertThat(documented.attributionText()).as("documented attribution").isPresent();
        assertThat(BerlinBuildingSource.DESCRIPTION.attributionText()).isEqualTo(documented.attributionText());
    }

    @Test
    void given_the_constants_then_they_name_the_namespace_key_geometry_and_crs_of_the_service() {
        assertThat(BerlinBuildingSource.SOURCE_NAMESPACE).isEqualTo("waermeplanung");
        assertThat(BerlinBuildingSource.AREA_KEY).isEqualTo("blocknr");
        assertThat(BerlinBuildingSource.GEOMETRY).isEqualTo("geom");
        assertThat(BerlinBuildingSource.SOURCE_SRID).isEqualTo(25833);
    }

    // --- both layers become areas with their value ---

    @Test
    void given_the_recorded_responses_when_read_then_each_block_becomes_a_berlin_area_with_the_value_of_its_layer() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceAnswering(request -> StubResponse.ok(
                isLayer(TYPE_NAME_BUILDING_TYPE).test(request) ? load(TYPE_THREE_BLOCKS) : load(AGE_THREE_BLOCKS))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        type("005643", BuildingTypeCategory.NON_RESIDENTIAL_BUILDING),
                        type("051090", BuildingTypeCategory.NON_RESIDENTIAL_BUILDING),
                        type("103611", BuildingTypeCategory.NON_RESIDENTIAL_BUILDING),
                        age("005643", BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS),
                        age("048039", BuildingAgeClass.BEFORE_1919),
                        age("188630", BuildingAgeClass.FROM_2001_TO_2010));
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_mixed_unknown_and_no_residential_buildings_when_read_then_they_are_values_of_their_own() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(typeMember("001001", "Unbekannt"), typeMember("001002", "NWG")),
                List.of(
                        ageMember("001001", "Gemischte Wohnbebauung diverser Baujahre"),
                        ageMember("001002", "keine Wohngebäude"))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        type("001001", BuildingTypeCategory.UNKNOWN),
                        type("001002", BuildingTypeCategory.NON_RESIDENTIAL_BUILDING),
                        age("001001", BuildingAgeClass.MIXED),
                        age("001002", BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS));
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_unsorted_layers_when_read_then_building_types_come_first_and_each_layer_is_sorted_by_key() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(typeMember("001003", "EFH"), typeMember("001001", "RH"), typeMember("001002", "MFH")),
                List.of(
                        ageMember("001002", "1919-1948"),
                        ageMember("001003", "1949-1978"),
                        ageMember("001001", "1979-1990"))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        type("001001", BuildingTypeCategory.TERRACED_HOUSE),
                        type("001002", BuildingTypeCategory.APARTMENT_BUILDING),
                        type("001003", BuildingTypeCategory.DETACHED_HOUSE),
                        age("001001", BuildingAgeClass.FROM_1979_TO_1990),
                        age("001002", BuildingAgeClass.FROM_1919_TO_1948),
                        age("001003", BuildingAgeClass.FROM_1949_TO_1978));
    }

    @Test
    void given_blocks_with_several_polygons_and_a_hole_when_read_then_they_are_kept_as_2d_wkb_in_25833()
            throws ParseException {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(withGeometry(typeMember("001001", "EFH"), MULTIPART_GEOMETRY)),
                List.of(withGeometry(ageMember("001001", "vor1919"), GEOMETRY_WITH_HOLE))));

        assertThat(result.areas())
                .hasSize(2)
                .allSatisfy(imported -> assertThat(imported.geometry().srid()).isEqualTo(25833));
        Geometry multipart = decoded(result.areas().get(0));
        assertThat(multipart).isInstanceOf(MultiPolygon.class);
        assertThat(multipart.getNumGeometries()).isEqualTo(2);
        assertThat(multipart.getCoordinate().getZ()).isNaN();
        Geometry withHole = decoded(result.areas().get(1));
        assertThat(withHole.getNumGeometries()).isEqualTo(1);
        assertThat(((Polygon) withHole.getGeometryN(0)).getNumInteriorRing()).isEqualTo(1);
        assertThat(result.anomalies()).isEmpty();
    }

    // --- requests and pages ---

    @Test
    void given_both_layers_when_read_then_only_key_value_and_geometry_are_requested_sorted_by_the_block_key() {
        sourceServing(TWO_TYPES, TWO_AGES).read(batch -> {});

        assertThat(stub.requests()).hasSize(2);
        assertThat(requestOf(TYPE_NAME_BUILDING_TYPE).parameter("PROPERTYNAME").split(","))
                .containsExactlyInAnyOrder("blocknr", TYPE_VALUE, "geom");
        assertThat(requestOf(TYPE_NAME_BUILDING_AGE).parameter("PROPERTYNAME").split(","))
                .containsExactlyInAnyOrder("blocknr", AGE_VALUE, "geom");
        assertThat(stub.requests())
                .allSatisfy(request -> assertThat(request.parameter("SORTBY")).isEqualTo("blocknr ASC"));
    }

    @Test
    void given_layers_with_several_pages_when_read_then_the_blocks_of_all_pages_are_contained_once() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(typeMember("001001", "EFH"), typeMember("001002", "RH"), typeMember("001003", "MFH")),
                List.of(
                        ageMember("001001", "1991-2000"),
                        ageMember("001002", "2001-2010"),
                        ageMember("001003", "2011-2019"),
                        ageMember("001004", "2020 und später"),
                        ageMember("001005", "vor1919"))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        type("001001", BuildingTypeCategory.DETACHED_HOUSE),
                        type("001002", BuildingTypeCategory.TERRACED_HOUSE),
                        type("001003", BuildingTypeCategory.APARTMENT_BUILDING),
                        age("001001", BuildingAgeClass.FROM_1991_TO_2000),
                        age("001002", BuildingAgeClass.FROM_2001_TO_2010),
                        age("001003", BuildingAgeClass.FROM_2011_TO_2019),
                        age("001004", BuildingAgeClass.SINCE_2020),
                        age("001005", BuildingAgeClass.BEFORE_1919));
        assertThat(stub.requests())
                .extracting(request -> request.parameter("TYPENAMES"), StubRequest::startIndex)
                .containsExactlyInAnyOrder(
                        tuple(TYPE_NAME_BUILDING_TYPE, 0),
                        tuple(TYPE_NAME_BUILDING_TYPE, 2),
                        tuple(TYPE_NAME_BUILDING_AGE, 0),
                        tuple(TYPE_NAME_BUILDING_AGE, 2),
                        tuple(TYPE_NAME_BUILDING_AGE, 4));
    }

    @Test
    void given_an_unusable_first_page_when_read_then_it_fails_before_the_next_page_is_requested() {
        BerlinBuildingSource source = sourceServing(
                List.of(typeMember("001001", "EFH"), typeMember("001001", "EFH"), typeMember("001002", "EFH")),
                TWO_AGES);

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> source.read(batch -> {}));
        assertThat(stub.requests())
                .filteredOn(isLayer(TYPE_NAME_BUILDING_TYPE))
                .extracting(StubRequest::startIndex)
                .containsExactly(0);
    }

    // --- missing and unlisted values ---

    @Test
    void given_an_absent_value_when_read_then_it_is_missing_and_there_is_no_anomaly() {
        BuildingCheckReading result = BuildingCheckReading.of(
                sourceServing(List.of(typeMemberWithoutValue("001001")), List.of(ageMemberWithoutValue("001001"))));

        assertBothValuesAreMissing(result);
        assertThat(result.anomalies()).isEmpty();
    }

    @ParameterizedTest(name = "value \"{0}\"")
    @ValueSource(strings = {"", "  "})
    void given_an_empty_value_when_read_then_it_is_missing_and_there_is_no_anomaly(String empty) {
        BuildingCheckReading result = BuildingCheckReading.of(
                sourceServing(List.of(typeMember("001001", empty)), List.of(ageMember("001001", empty))));

        assertBothValuesAreMissing(result);
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_an_unlisted_value_when_read_then_it_is_missing_and_reported_with_the_raw_value() {
        BuildingCheckReading result = BuildingCheckReading.of(
                sourceServing(List.of(typeMember("001001", "Doppelhaus")), List.of(ageMember("001001", "vor 1919"))));

        assertBothValuesAreMissing(result);
        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly("001001", TYPE_VALUE, "Doppelhaus"),
                        new SourceAnomaly("001001", AGE_VALUE, "vor 1919"));
    }

    @Test
    void given_a_value_of_the_other_layer_when_read_then_it_is_missing_and_reported() {
        BuildingCheckReading result = BuildingCheckReading.of(
                sourceServing(List.of(typeMember("001001", "vor1919")), List.of(ageMember("001001", "EFH"))));

        assertBothValuesAreMissing(result);
        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly("001001", TYPE_VALUE, "vor1919"),
                        new SourceAnomaly("001001", AGE_VALUE, "EFH"));
    }

    // --- blocks in only one layer ---

    @Test
    void given_blocks_in_only_one_layer_when_read_then_they_are_stored_for_this_layer_without_an_anomaly() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(typeMember("001001", "EFH"), typeMember("001002", "RH")),
                List.of(ageMember("001002", "vor1919"), ageMember("001003", "keine Wohngebäude"))));

        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        type("001001", BuildingTypeCategory.DETACHED_HOUSE),
                        type("001002", BuildingTypeCategory.TERRACED_HOUSE),
                        age("001002", BuildingAgeClass.BEFORE_1919),
                        age("001003", BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS));
        assertThat(result.anomalies()).isEmpty();
    }

    // --- invalid geometries and the order of the anomalies ---

    @Test
    void given_an_invalid_geometry_when_read_then_the_block_keeps_its_value_and_geometry_and_is_reported()
            throws ParseException {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(withGeometry(typeMember("001001", "EFH"), INVALID_GEOMETRY)),
                List.of(ageMember("001001", "vor1919"))));

        ImportedBuildingCheckArea invalid = result.areas().getFirst();
        assertThat(invalid.area()).isEqualTo(type("001001", BuildingTypeCategory.DETACHED_HOUSE));
        assertThat(decoded(invalid).isValid()).as("passed on unrepaired").isFalse();
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly("001001", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION));
    }

    @Test
    void given_anomalies_of_every_kind_when_read_then_they_are_ordered_by_layer_key_and_value_before_geometry() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(
                List.of(typeMember("001003", "abc"), withGeometry(typeMember("001002", "xyz"), INVALID_GEOMETRY)),
                List.of(ageMember("001002", "1850"), withGeometry(ageMember("001001", "vor1919"), INVALID_GEOMETRY))));

        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly("001002", TYPE_VALUE, "xyz"),
                        new SourceAnomaly("001002", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION),
                        new SourceAnomaly("001003", TYPE_VALUE, "abc"),
                        new SourceAnomaly("001001", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION),
                        new SourceAnomaly("001002", AGE_VALUE, "1850"));
    }

    // --- failures ---

    @Test
    void given_an_empty_building_type_layer_when_read_then_it_fails_and_names_the_layer() {
        BerlinBuildingSource source = sourceServing(List.of(), TWO_AGES);

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining(TYPE_LAYER);
    }

    @Test
    void given_an_empty_building_age_layer_when_read_then_it_fails_and_names_the_layer() {
        BerlinBuildingSource source = sourceServing(TWO_TYPES, List.of());

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining(AGE_LAYER);
    }

    @Test
    void given_a_duplicate_block_on_two_pages_of_the_type_layer_when_read_then_it_fails_and_names_block_and_layer() {
        BerlinBuildingSource source = sourceServing(
                List.of(typeMember("001001", "EFH"), typeMember("001002", "EFH"), typeMember("001002", "EFH")),
                TWO_AGES);

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining("001002")
                .withMessageContaining(TYPE_LAYER);
    }

    @Test
    void given_a_duplicate_block_in_the_age_layer_when_read_then_it_fails_and_names_block_and_layer() {
        BerlinBuildingSource source =
                sourceServing(TWO_TYPES, List.of(ageMember("001001", "vor1919"), ageMember("001001", "vor1919")));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining("001001")
                .withMessageContaining(AGE_LAYER);
    }

    @Test
    void given_a_type_block_without_geometry_when_read_then_it_fails_and_names_the_block() {
        BerlinBuildingSource source = sourceServing(List.of(withoutGeometry(typeMember("001001", "EFH"))), TWO_AGES);

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining("area 001001 has no polygon geometry");
    }

    @Test
    void given_an_age_block_without_geometry_when_read_then_it_fails_and_names_the_block() {
        BerlinBuildingSource source =
                sourceServing(TWO_TYPES, List.of(withoutGeometry(ageMember("001002", "vor1919"))));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining("area 001002 has no polygon geometry");
    }

    @ParameterizedTest
    @ValueSource(strings = {TYPE_NAME_BUILDING_TYPE, TYPE_NAME_BUILDING_AGE})
    void given_http_500_for_one_layer_when_read_then_it_fails_without_a_result(String typeName) {
        BerlinBuildingSource source =
                sourceAnswering(overriding(isLayer(typeName), StubResponse.status(500, "Internal Server Error")));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining("500");
    }

    @Test
    void given_fewer_building_types_than_announced_when_read_then_it_fails_and_names_the_layer() {
        assertFailsWithIncompletePages(TYPE_NAME_BUILDING_TYPE, typePage(3, TWO_TYPES), typePage(3, List.of()));
    }

    @Test
    void given_fewer_building_ages_than_announced_when_read_then_it_fails_and_names_the_layer() {
        assertFailsWithIncompletePages(TYPE_NAME_BUILDING_AGE, agePage(3, TWO_AGES), agePage(3, List.of()));
    }

    // --- hand-over in batches (#146) ---

    @Test
    void given_both_layers_when_read_then_each_layer_is_handed_over_as_one_batch() {
        BuildingCheckReading result = BuildingCheckReading.of(sourceServing(TWO_TYPES, TWO_AGES));

        assertThat(result.batches())
                .extracting(batch ->
                        batch.stream().map(ImportedBuildingCheckArea::area).toList())
                .containsExactly(
                        List.of(
                                type("001001", BuildingTypeCategory.DETACHED_HOUSE),
                                type("001002", BuildingTypeCategory.LARGE_APARTMENT_BUILDING)),
                        List.of(
                                age("001001", BuildingAgeClass.BEFORE_1919),
                                age("001002", BuildingAgeClass.SINCE_2020)));
    }

    @Test
    void given_an_unusable_second_layer_when_read_then_it_fails_and_nothing_is_handed_over() {
        BerlinBuildingSource source = sourceServing(TWO_TYPES, List.of());
        List<List<ImportedBuildingCheckArea>> batches = new ArrayList<>();

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> source.read(batches::add));
        assertThat(batches).isEmpty();
    }

    @Test
    void given_the_consumer_fails_when_read_then_its_exception_propagates_and_no_further_batch_is_handed_over() {
        BerlinBuildingSource source = sourceServing(TWO_TYPES, TWO_AGES);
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
    void given_a_null_client_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BerlinBuildingSource(null, parser(), new BerlinBuildingValueMapper()));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BerlinBuildingSource(unconnectedClient(), null, new BerlinBuildingValueMapper()));
    }

    @Test
    void given_a_null_mapper_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BerlinBuildingSource(unconnectedClient(), parser(), null));
    }

    // --- stub service and test data ---

    private BerlinBuildingSource sourceServing(List<String> typeMembers, List<String> ageMembers) {
        return sourceAnswering(serving(typeMembers, ageMembers));
    }

    /** Wired from the constants of the source, like the import application does. */
    private BerlinBuildingSource sourceAnswering(Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        BerlinWfsClient client = new BerlinWfsClient(
                new BerlinWfsSettings(stub.baseUrl(), PAGE_SIZE, Duration.ofSeconds(5)),
                WfsStubServer.httpClient(),
                BerlinBuildingSource.AREA_KEY);
        return new BerlinBuildingSource(client, parser(), new BerlinBuildingValueMapper());
    }

    /** The two blocks per layer, but the given answer for the matching requests. */
    private static Function<StubRequest, StubResponse> overriding(Predicate<StubRequest> matches, StubResponse answer) {
        Function<StubRequest, StubResponse> complete = serving(TWO_TYPES, TWO_AGES);
        return request -> matches.test(request) ? answer : complete.apply(request);
    }

    private void assertFailsWithIncompletePages(String typeName, String firstPage, String emptyPage) {
        Function<StubRequest, StubResponse> complete = serving(TWO_TYPES, TWO_AGES);
        BerlinBuildingSource source = sourceAnswering(request -> {
            if (!isLayer(typeName).test(request)) {
                return complete.apply(request);
            }
            return StubResponse.ok(request.startIndex() == 0 ? firstPage : emptyPage);
        });

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> source.read(batch -> {}))
                .withMessageContaining(typeName);
    }

    private static Predicate<StubRequest> isLayer(String typeName) {
        return request -> typeName.equals(request.parameter("TYPENAMES"));
    }

    private StubRequest requestOf(String typeName) {
        return stub.requests().stream().filter(isLayer(typeName)).findFirst().orElseThrow();
    }

    private static BerlinWfsClient unconnectedClient() {
        return new BerlinWfsClient(BerlinWfsSettings.defaults(), WfsStubServer.httpClient());
    }

    private static WfsFeatureParser parser() {
        return new WfsFeatureParser(
                BerlinBuildingSource.SOURCE_NAMESPACE,
                BerlinBuildingSource.AREA_KEY,
                BerlinBuildingSource.GEOMETRY,
                BerlinBuildingSource.SOURCE_SRID);
    }

    private static BuildingCheckArea type(String blockKey, BuildingTypeCategory category) {
        return block(blockKey, new BuildingType(Optional.of(category)));
    }

    private static BuildingCheckArea age(String blockKey, BuildingAgeClass ageClass) {
        return block(blockKey, new BuildingAge(Optional.of(ageClass)));
    }

    private static BuildingCheckArea block(String blockKey, BuildingCheckFact fact) {
        return new BuildingCheckArea(City.BERLIN, new SourceReference("DS-BER-01", blockKey), fact);
    }

    private static void assertBothValuesAreMissing(BuildingCheckReading result) {
        assertThat(result.areas())
                .extracting(ImportedBuildingCheckArea::area)
                .containsExactly(
                        block("001001", new BuildingType(Optional.empty())),
                        block("001001", new BuildingAge(Optional.empty())));
    }

    private static Geometry decoded(ImportedBuildingCheckArea imported) throws ParseException {
        return new WKBReader().read(imported.geometry().wkb());
    }
}
