package de.myheatplan.adapters.importing.hamburg;

import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.EXCEPTION_REPORT_UNKNOWN_TYPE;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.EXISTING_NETWORK;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.EXPANSION_FROM_2035;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.KEY_DECENTRALISED;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.KEY_EQUALLY_SUITED;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.KEY_EXISTING_NETWORK;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.KEY_EXPANSION_FROM_2026;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.KEY_EXPANSION_FROM_2030;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.KEY_EXPANSION_FROM_2035;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.KEY_INVALID_RING;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.KEY_MULTIPART;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.KEY_OWN_INITIATIVE;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.KEY_WITHOUT_RECOMMENDATION;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.KEY_WITH_HOLE;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.OWN_INITIATIVE;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.RING_SELF_INTERSECTION;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.TARGET_INVALID_RING;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.featureCollection;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.featureCollectionWithKeys;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.hits;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.load;
import static de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures.recordedMember;
import static de.myheatplan.adapters.importing.wfs.WfsXml.replaceOnce;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.tuple;

import de.myheatplan.adapters.importing.DataSourcesDocument;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.adapters.importing.wfs.WfsStubServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.HeatSupplyAreaSource;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedArea;
import de.myheatplan.usecases.importing.SourceAnomaly;
import de.myheatplan.usecases.importing.SourceReadResult;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

class HamburgHeatSupplyAreaSourceTest {

    private static final String HAMBURG_NAMESPACE = "https://registry.gdi-de.org/id/de.hh.up";
    private static final Year TARGET_YEAR = Year.of(2040);
    private static final String UNKNOWN_VALUE = "Wärmenetzausbau ab 2045";
    private static final List<String> KEYS_SORTED =
            List.of("BG04476", "BG04995", "BG09818", "BG10108", "BG11124", "BG15786", "BG25019", "EBG0010");

    private final WfsFeatureParser parser = new WfsFeatureParser(HAMBURG_NAMESPACE, "gebietseinheit", "geom", 25832);
    private final HamburgTargetScenarioMapper mapper = new HamburgTargetScenarioMapper();
    private WfsStubServer stub;

    @TempDir
    private Path downloadDirectory;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    // --- #52 criterion 3: license and attribution are defined once and match docs/data-sources.md ---

    @Test
    void given_the_description_then_its_source_id_is_the_source_id_of_this_source() {
        assertThat(HamburgHeatSupplyAreaSource.DESCRIPTION).isNotNull();
        assertThat(HamburgHeatSupplyAreaSource.DESCRIPTION.sourceId())
                .isEqualTo(HamburgHeatSupplyAreaSource.SOURCE_ID)
                .isEqualTo("DS-HH-04");
    }

    /** The data set of this source in {@code data_version} (#119). */
    @Test
    void given_the_description_then_its_data_set_is_heat_supply_areas() {
        assertThat(HamburgHeatSupplyAreaSource.DESCRIPTION.dataSet()).isEqualTo(DataSet.HEAT_SUPPLY_AREAS);
    }

    @Test
    void given_the_description_then_license_id_name_and_url_match_the_ds_hh_04_row_in_the_data_sources() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-HH-04");

        assertThat(HamburgHeatSupplyAreaSource.DESCRIPTION).isNotNull();
        assertThat(documented.licenseId()).as("documented license id").isEqualTo("dl-de/by-2-0");
        assertThat(documented.licenseUrl())
                .as("documented license url")
                .isEqualTo(URI.create("https://www.govdata.de/dl-de/by-2-0"));
        assertThat(HamburgHeatSupplyAreaSource.DESCRIPTION.license().id()).isEqualTo(documented.licenseId());
        assertThat(HamburgHeatSupplyAreaSource.DESCRIPTION.license().url()).isEqualTo(documented.licenseUrl());
        assertThat(HamburgHeatSupplyAreaSource.DESCRIPTION.license().name()).isEqualTo(documented.licenseName());
    }

    @Test
    void given_the_description_then_the_attribution_text_is_the_required_text_of_the_docs() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-HH-04");

        assertThat(HamburgHeatSupplyAreaSource.DESCRIPTION).isNotNull();
        assertThat(documented.attributionText())
                .as("documented attribution")
                .contains("Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft");
        assertThat(HamburgHeatSupplyAreaSource.DESCRIPTION.attributionText()).isEqualTo(documented.attributionText());
    }

    @Test
    void given_a_hamburg_source_then_it_implements_the_heat_supply_area_source_port() {
        assertThat(sourceServing("8", load(TARGET_ONE_AREA_PER_VALUE))).isInstanceOf(HeatSupplyAreaSource.class);
    }

    @Test
    void given_the_source_id_then_it_is_the_id_of_the_target_scenario_in_the_data_sources() {
        assertThat(HamburgHeatSupplyAreaSource.SOURCE_ID).isEqualTo("DS-HH-04");
    }

    @Test
    void given_eight_recorded_area_units_when_read_then_each_becomes_one_hamburg_area_keyed_by_gebietseinheit_sorted() {
        SourceReadResult result =
                sourceServing("8", load(TARGET_ONE_AREA_PER_VALUE)).read();

        assertThat(result.areas())
                .extracting(
                        imported -> imported.area().city(),
                        imported -> imported.area().sourceRef())
                .containsExactlyElementsOf(KEYS_SORTED.stream()
                        .map(key -> tuple(City.HAMBURG, new SourceReference("DS-HH-04", key)))
                        .toList());
    }

    @Test
    void given_eight_recorded_area_units_when_read_then_each_area_has_exactly_one_target_statement_for_2040() {
        SourceReadResult result =
                sourceServing("8", load(TARGET_ONE_AREA_PER_VALUE)).read();

        assertThat(result.areas())
                .hasSize(8)
                .allSatisfy(imported -> assertThat(imported.area().outlook())
                        .singleElement()
                        .satisfies(statement -> {
                            assertThat(statement.kind()).isEqualTo(StatementKind.TARGET);
                            assertThat(statement.referenceYear()).isEqualTo(TARGET_YEAR);
                            assertThat(statement.networkKind()).isEmpty();
                        }));
    }

    @Test
    void given_one_area_per_recommendation_when_read_then_each_statement_follows_the_hamburg_mapping_table() {
        SourceReadResult result =
                sourceServing("8", load(TARGET_ONE_AREA_PER_VALUE)).read();

        Map<String, SupplyStatement> expected = Map.of(
                KEY_EXISTING_NETWORK, statement(HeatSupplyCategory.HEAT_NETWORK_EXISTING, null, null),
                KEY_EXPANSION_FROM_2026, statement(HeatSupplyCategory.HEAT_NETWORK_PLANNED, null, 2026),
                KEY_EXPANSION_FROM_2030, statement(HeatSupplyCategory.HEAT_NETWORK_PLANNED, null, 2030),
                KEY_EXPANSION_FROM_2035, statement(HeatSupplyCategory.HEAT_NETWORK_PLANNED, null, 2035),
                KEY_OWN_INITIATIVE,
                        statement(
                                HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                                HeatSupplyQualifier.OWN_INITIATIVE_REQUIRED,
                                null),
                KEY_EQUALLY_SUITED,
                        statement(
                                HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                                HeatSupplyQualifier.EQUALLY_SUITED_FOR_DECENTRALISED,
                                null),
                KEY_DECENTRALISED, statement(HeatSupplyCategory.DECENTRALISED, null, null),
                KEY_WITHOUT_RECOMMENDATION, statement(HeatSupplyCategory.NO_INFORMATION, null, null));
        assertThat(result.areas())
                .hasSize(8)
                .allSatisfy(imported -> assertThat(imported.area().outlook())
                        .containsExactly(
                                expected.get(imported.area().sourceRef().areaKey())));
    }

    @Test
    void given_the_urban_development_area_without_empfehlung_when_read_then_it_has_no_information_and_no_anomaly() {
        SourceReadResult result =
                sourceServing("8", load(TARGET_ONE_AREA_PER_VALUE)).read();

        assertThat(areaWithKey(result, KEY_WITHOUT_RECOMMENDATION).outlook())
                .extracting(SupplyStatement::category)
                .containsExactly(HeatSupplyCategory.NO_INFORMATION);
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_eight_recorded_area_units_when_read_then_each_geometry_is_the_parsed_multipolygon_as_2d_wkb_in_25832()
            throws ParseException {
        String body = load(TARGET_ONE_AREA_PER_VALUE);
        List<WfsFeature> parsed = parser.parse(body);

        SourceReadResult result = sourceServing("8", body).read();

        assertThat(result.areas()).hasSize(8);
        for (ImportedArea imported : result.areas()) {
            String key = imported.area().sourceRef().areaKey();
            Geometry decoded = new WKBReader().read(imported.geometry().wkb());
            assertThat(imported.geometry().srid()).as("SRID of %s", key).isEqualTo(25832);
            assertThat(decoded).as("geometry type of %s", key).isInstanceOf(MultiPolygon.class);
            assertThat(decoded.equalsExact(geometryOf(parsed, key)))
                    .as("WKB round trip of %s", key)
                    .isTrue();
            assertThat(decoded.getCoordinate().getZ())
                    .as("2D geometry of %s", key)
                    .isNaN();
        }
    }

    @Test
    void given_the_recorded_multipart_area_and_area_with_a_hole_when_read_then_polygons_and_rings_are_preserved()
            throws ParseException {
        String body = featureCollectionWithKeys(List.of(KEY_WITH_HOLE, KEY_MULTIPART));

        SourceReadResult result = sourceServing("2", body).read();

        assertThat(result.areas())
                .extracting(imported -> imported.area().sourceRef().areaKey())
                .containsExactly(KEY_MULTIPART, KEY_WITH_HOLE);
        Geometry multipart =
                new WKBReader().read(result.areas().get(0).geometry().wkb());
        assertThat(multipart.getNumGeometries()).isEqualTo(2);
        assertThat(((Polygon) multipart.getGeometryN(0)).getNumInteriorRing()).isZero();
        assertThat(((Polygon) multipart.getGeometryN(1)).getNumInteriorRing()).isZero();
        Geometry withHole =
                new WKBReader().read(result.areas().get(1).geometry().wkb());
        assertThat(withHole.getNumGeometries()).isEqualTo(1);
        Polygon polygon = (Polygon) withHole.getGeometryN(0);
        assertThat(polygon.getNumInteriorRing()).isEqualTo(1);
        assertThat(polygon.getInteriorRingN(0).getNumPoints()).isEqualTo(4);
    }

    @Test
    void given_a_successful_read_when_it_returns_then_the_download_directory_is_empty() {
        SourceReadResult result =
                sourceServing("8", load(TARGET_ONE_AREA_PER_VALUE)).read();

        assertThat(result.areas()).hasSize(8);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void
            given_an_unknown_empfehlung_when_read_then_the_statement_is_unknown_and_an_anomaly_with_the_raw_value_is_reported() {
        String body = replaceOnce(
                load(TARGET_ONE_AREA_PER_VALUE),
                "<de.hh.up:empfehlung>" + EXPANSION_FROM_2035 + "</de.hh.up:empfehlung>",
                "<de.hh.up:empfehlung>" + UNKNOWN_VALUE + "</de.hh.up:empfehlung>");

        SourceReadResult result = sourceServing("8", body).read();

        assertThat(areaWithKey(result, KEY_EXPANSION_FROM_2035).outlook())
                .containsExactly(statement(HeatSupplyCategory.UNKNOWN, null, null));
        assertThat(result.areas()).hasSize(8);
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly(KEY_EXPANSION_FROM_2035, "empfehlung", UNKNOWN_VALUE));
    }

    @Test
    void given_several_unknown_values_when_read_then_the_anomalies_are_sorted_by_area_key() {
        String ownInitiativeUnknown = replaceOnce(
                load(TARGET_ONE_AREA_PER_VALUE),
                "<de.hh.up:empfehlung>" + OWN_INITIATIVE + "</de.hh.up:empfehlung>",
                "<de.hh.up:empfehlung>Neue Kategorie</de.hh.up:empfehlung>");
        String body = replaceOnce(
                ownInitiativeUnknown,
                "<de.hh.up:empfehlung>" + EXPANSION_FROM_2035 + "</de.hh.up:empfehlung>",
                "<de.hh.up:empfehlung>" + UNKNOWN_VALUE + "</de.hh.up:empfehlung>");

        SourceReadResult result = sourceServing("8", body).read();

        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly(KEY_EXPANSION_FROM_2035, "empfehlung", UNKNOWN_VALUE),
                        new SourceAnomaly(KEY_OWN_INITIATIVE, "empfehlung", "Neue Kategorie"));
    }

    @ParameterizedTest(name = "hits numberMatched {0}")
    @ValueSource(strings = {"7", "9", "26160"})
    void given_a_hits_count_other_than_the_number_of_parsed_features_when_read_then_it_fails(String announced) {
        HamburgHeatSupplyAreaSource source = sourceServing(announced, load(TARGET_ONE_AREA_PER_VALUE));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_duplicate_gebietseinheit_when_read_then_it_fails() {
        String duplicate = recordedMember(KEY_DECENTRALISED);
        String body = featureCollection(List.of(duplicate, recordedMember(KEY_EQUALLY_SUITED), duplicate));

        HamburgHeatSupplyAreaSource source = sourceServing("3", body);

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_feature_without_geometry_when_read_then_it_fails() {
        String body =
                load(TARGET_ONE_AREA_PER_VALUE).replaceFirst("(?s)\\s*<de\\.hh\\.up:geom>.*?</de\\.hh\\.up:geom>", "");

        HamburgHeatSupplyAreaSource source = sourceServing("8", body);

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_http_500_for_the_features_when_read_then_it_fails_without_a_result() {
        HamburgHeatSupplyAreaSource source = sourceAnswering(request ->
                isHits(request) ? StubResponse.ok(hits("8")) : StubResponse.status(500, "Internal Server Error"));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_the_recorded_exception_report_when_read_then_it_fails_without_a_result() {
        HamburgHeatSupplyAreaSource source =
                sourceAnswering(request -> StubResponse.status(400, load(EXCEPTION_REPORT_UNKNOWN_TYPE)));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_feature_response_slower_than_the_timeout_when_read_then_it_fails_without_a_result() {
        stub = WfsStubServer.start(request -> isHits(request)
                ? StubResponse.ok(hits("8"))
                : StubResponse.ok(load(TARGET_ONE_AREA_PER_VALUE)).delayedBy(Duration.ofSeconds(3)));
        HamburgWfsClient client = new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), Duration.ofMillis(300), downloadDirectory),
                WfsStubServer.httpClient());
        HamburgHeatSupplyAreaSource source = new HamburgHeatSupplyAreaSource(client, parser, mapper);

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_a_truncated_feature_response_when_read_then_it_fails_without_a_result() {
        String complete = load(TARGET_ONE_AREA_PER_VALUE);
        String truncated = complete.substring(0, complete.length() / 2);

        HamburgHeatSupplyAreaSource source = sourceServing("8", truncated);

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    // --- #51: parser parameters for the wiring ---

    @Test
    void given_the_parser_constants_then_they_name_the_namespace_key_geometry_and_crs_of_the_ds_hh_04_layer() {
        assertThat(HamburgHeatSupplyAreaSource.SOURCE_NAMESPACE).isEqualTo(HAMBURG_NAMESPACE);
        assertThat(HamburgHeatSupplyAreaSource.AREA_KEY).isEqualTo("gebietseinheit");
        assertThat(HamburgHeatSupplyAreaSource.GEOMETRY).isEqualTo("geom");
        assertThat(HamburgHeatSupplyAreaSource.SOURCE_SRID).isEqualTo(25832);
    }

    @Test
    void given_a_parser_built_from_the_constants_when_read_then_all_recorded_area_units_are_read() {
        WfsFeatureParser parserFromConstants = new WfsFeatureParser(
                HamburgHeatSupplyAreaSource.SOURCE_NAMESPACE,
                HamburgHeatSupplyAreaSource.AREA_KEY,
                HamburgHeatSupplyAreaSource.GEOMETRY,
                HamburgHeatSupplyAreaSource.SOURCE_SRID);
        stub = WfsStubServer.start(request ->
                isHits(request) ? StubResponse.ok(hits("8")) : StubResponse.ok(load(TARGET_ONE_AREA_PER_VALUE)));
        HamburgWfsClient client = new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), Duration.ofSeconds(5), downloadDirectory),
                WfsStubServer.httpClient());

        SourceReadResult result = new HamburgHeatSupplyAreaSource(client, parserFromConstants, mapper).read();

        assertThat(result.areas())
                .extracting(imported -> imported.area().sourceRef().areaKey())
                .containsExactlyElementsOf(KEYS_SORTED);
    }

    // --- #51: invalid geometries are imported and reported ---

    @Test
    void
            given_the_recorded_area_with_a_ring_self_intersection_when_read_then_it_is_imported_and_reported_as_geometry_anomaly() {
        SourceReadResult result = sourceServing("1", load(TARGET_INVALID_RING)).read();

        assertThat(result.areas())
                .extracting(imported -> imported.area().sourceRef())
                .containsExactly(new SourceReference("DS-HH-04", KEY_INVALID_RING));
        assertThat(areaWithKey(result, KEY_INVALID_RING).outlook())
                .containsExactly(statement(HeatSupplyCategory.HEAT_NETWORK_EXISTING, null, null));
        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly(KEY_INVALID_RING, SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION));
    }

    @Test
    void given_the_recorded_area_with_a_ring_self_intersection_when_read_then_its_geometry_is_passed_on_unchanged()
            throws ParseException {
        String body = load(TARGET_INVALID_RING);
        MultiPolygon parsed = geometryOf(parser.parse(body), KEY_INVALID_RING);

        SourceReadResult result = sourceServing("1", body).read();

        Geometry decoded =
                new WKBReader().read(result.areas().getFirst().geometry().wkb());
        assertThat(parsed.isValid()).as("recorded geometry is invalid").isFalse();
        assertThat(decoded.equalsExact(parsed))
                .as("WKB round trip of the invalid geometry")
                .isTrue();
        assertThat(result.areas().getFirst().geometry().srid()).isEqualTo(25832);
    }

    @Test
    void given_an_invalid_geometry_and_an_unknown_empfehlung_in_one_area_when_read_then_both_anomalies_are_reported() {
        String body = replaceOnce(
                load(TARGET_INVALID_RING),
                "<de.hh.up:empfehlung>" + EXISTING_NETWORK + "</de.hh.up:empfehlung>",
                "<de.hh.up:empfehlung>" + UNKNOWN_VALUE + "</de.hh.up:empfehlung>");

        SourceReadResult result = sourceServing("1", body).read();

        assertThat(result.areas()).hasSize(1);
        assertThat(result.anomalies())
                .containsExactlyInAnyOrder(
                        new SourceAnomaly(KEY_INVALID_RING, "empfehlung", UNKNOWN_VALUE),
                        new SourceAnomaly(KEY_INVALID_RING, SourceAnomaly.GEOMETRY_FIELD, RING_SELF_INTERSECTION));
    }

    @Test
    void given_valid_recorded_geometries_with_several_polygons_and_a_hole_when_read_then_no_anomaly_is_reported() {
        String body = featureCollectionWithKeys(List.of(KEY_WITH_HOLE, KEY_MULTIPART));

        SourceReadResult result = sourceServing("2", body).read();

        assertThat(result.areas()).hasSize(2);
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_eight_valid_recorded_geometries_when_read_then_no_geometry_anomaly_is_reported() {
        SourceReadResult result =
                sourceServing("8", load(TARGET_ONE_AREA_PER_VALUE)).read();

        assertThat(result.areas()).hasSize(8);
        assertThat(result.anomalies()).extracting(SourceAnomaly::field).doesNotContain(SourceAnomaly.GEOMETRY_FIELD);
    }

    @Test
    void given_a_null_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HamburgHeatSupplyAreaSource(null, parser, mapper));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        HamburgWfsClient client = new HamburgWfsClient(HamburgWfsSettings.defaults(), WfsStubServer.httpClient());

        assertThatNullPointerException().isThrownBy(() -> new HamburgHeatSupplyAreaSource(client, null, mapper));
    }

    @Test
    void given_a_null_mapper_when_created_then_it_fails() {
        HamburgWfsClient client = new HamburgWfsClient(HamburgWfsSettings.defaults(), WfsStubServer.httpClient());

        assertThatNullPointerException().isThrownBy(() -> new HamburgHeatSupplyAreaSource(client, parser, null));
    }

    /** Serves the recorded hits response with the given numberMatched and the given GetFeature body. */
    private HamburgHeatSupplyAreaSource sourceServing(String announcedCount, String featureBody) {
        String hitsBody = hits(announcedCount);
        return sourceAnswering(request -> isHits(request) ? StubResponse.ok(hitsBody) : StubResponse.ok(featureBody));
    }

    private HamburgHeatSupplyAreaSource sourceAnswering(Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        HamburgWfsClient client = new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), Duration.ofSeconds(5), downloadDirectory),
                WfsStubServer.httpClient());
        return new HamburgHeatSupplyAreaSource(client, parser, mapper);
    }

    private static List<Path> filesIn(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            return files.toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean isHits(StubRequest request) {
        return "hits".equals(request.parameter("RESULTTYPE"));
    }

    private static SupplyStatement statement(
            HeatSupplyCategory category, HeatSupplyQualifier qualifier, Integer expectedFrom) {
        return new SupplyStatement(
                StatementKind.TARGET,
                TARGET_YEAR,
                category,
                Optional.ofNullable(qualifier),
                Optional.ofNullable(expectedFrom)
                        .map(year -> new ExpectedPeriod(Optional.of(Year.of(year)), Optional.empty())),
                Optional.empty());
    }

    private static MultiPolygon geometryOf(List<WfsFeature> features, String areaKey) {
        return (MultiPolygon) features.stream()
                .filter(feature -> feature.areaKey().equals(areaKey))
                .findFirst()
                .orElseThrow()
                .geometry()
                .orElseThrow();
    }

    private static HeatSupplyArea areaWithKey(SourceReadResult result, String areaKey) {
        return result.areas().stream()
                .map(ImportedArea::area)
                .filter(area -> area.sourceRef().areaKey().equals(areaKey))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no area with key " + areaKey));
    }
}
