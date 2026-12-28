package de.myheatplan.adapters.importing.berlin;

import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AA_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AB_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AC_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AD_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AE_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_EXISTING_NETWORK;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_NO_VALUES;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_PLANNED_EXTENSION;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.load;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.member;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.page;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.pageWithKeys;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.replaceOnce;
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
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.HeatSupplyAreaSource;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedArea;
import de.myheatplan.usecases.importing.SourceAnomaly;
import de.myheatplan.usecases.importing.SourceReadResult;
import java.net.URI;
import java.time.Duration;
import java.time.Year;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

class BerlinHeatSupplyAreaSourceTest {

    private static final String AE_TYPE_NAME = "waermeplanung:ae_waermeversorgungsgeb_2025";
    private static final String AA_TYPE_NAME = "waermeplanung:aa_waermeversorgungsgeb_2045";
    private static final String AD_TYPE_NAME = "waermeplanung:ad_waermeversorgungsgeb_2030";
    private static final String AC_TYPE_NAME = "waermeplanung:ac_waermeversorgungsgeb_2035";
    private static final String AB_TYPE_NAME = "waermeplanung:ab_waermeversorgungsgeb_2040";
    private static final String PLANNED_2030_TO_2035 =
            "Wärmenetzgebiet - Erschließungsperspektive zwischen 2030 und 2035";
    private static final String EXTENSION_2030_TO_2035 = "Fernwärme-Erweiterungsgebiet zwischen 2030 und 2035";
    private static final List<Year> BASE_YEARS =
            List.of(Year.of(2025), Year.of(2030), Year.of(2035), Year.of(2040), Year.of(2045));

    private static final Pattern NUMBER_MATCHED = Pattern.compile("numberMatched=\"([^\"]*)\"");

    private final WfsFeatureParser parser = new WfsFeatureParser("waermeplanung", "schl5", "geom", 25833);
    private final BerlinSupplyValueMapper mapper = new BerlinSupplyValueMapper();
    private WfsStubServer stub;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    // --- #52 criterion 3: license and attribution are defined once and match docs/data-sources.md ---

    @Test
    void given_the_description_then_its_source_id_is_the_source_id_of_this_source() {
        assertThat(BerlinHeatSupplyAreaSource.DESCRIPTION).isNotNull();
        assertThat(BerlinHeatSupplyAreaSource.DESCRIPTION.sourceId())
                .isEqualTo(BerlinHeatSupplyAreaSource.SOURCE_ID)
                .isEqualTo("DS-BER-01");
    }

    /** The data set of this source in {@code data_version} (#119). */
    @Test
    void given_the_description_then_its_data_set_is_heat_supply_areas() {
        assertThat(BerlinHeatSupplyAreaSource.DESCRIPTION.dataSet()).isEqualTo(DataSet.HEAT_SUPPLY_AREAS);
    }

    @Test
    void given_the_description_then_license_id_name_and_url_match_the_ds_ber_01_row_in_the_data_sources() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-BER-01");

        assertThat(BerlinHeatSupplyAreaSource.DESCRIPTION).isNotNull();
        assertThat(documented.licenseId()).as("documented license id").isEqualTo("cc-by/4.0");
        assertThat(documented.licenseUrl())
                .as("documented license url")
                .isEqualTo(URI.create("https://creativecommons.org/licenses/by/4.0/legalcode.de"));
        assertThat(BerlinHeatSupplyAreaSource.DESCRIPTION.license().id()).isEqualTo(documented.licenseId());
        assertThat(BerlinHeatSupplyAreaSource.DESCRIPTION.license().url()).isEqualTo(documented.licenseUrl());
        assertThat(BerlinHeatSupplyAreaSource.DESCRIPTION.license().name()).isEqualTo(documented.licenseName());
    }

    @Test
    void given_the_description_then_the_attribution_text_is_the_one_the_docs_mark_as_required() {
        DataSourcesDocument.Entry documented = DataSourcesDocument.read().entry("DS-BER-01");

        assertThat(BerlinHeatSupplyAreaSource.DESCRIPTION).isNotNull();
        assertThat(documented.attributionText())
                .as("documented attribution")
                .contains("Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz,"
                        + " restliche Daten: Geoportal / Wärmeplanung");
        assertThat(BerlinHeatSupplyAreaSource.DESCRIPTION.attributionText()).isEqualTo(documented.attributionText());
    }

    @Test
    void given_a_berlin_source_then_it_implements_the_heat_supply_area_source_port() {
        assertThat(sourceServing(load(AE_THREE_AREAS), load(AA_THREE_AREAS))).isInstanceOf(HeatSupplyAreaSource.class);
    }

    @Test
    void given_five_layers_when_read_then_each_layer_is_fetched_with_only_its_own_year_and_ae_with_the_geometry() {
        sourceServing(load(AE_THREE_AREAS), load(AA_THREE_AREAS)).read();

        assertThat(stub.requests())
                .extracting(request -> request.parameter("TYPENAMES"), request -> request.parameter("PROPERTYNAME"))
                .contains(
                        tuple(AE_TYPE_NAME, "schl5,wvg_2025,geom"),
                        tuple(AD_TYPE_NAME, "schl5,wvg_2030"),
                        tuple(AC_TYPE_NAME, "schl5,wvg_2035"),
                        tuple(AB_TYPE_NAME, "schl5,wvg_2040"),
                        tuple(AA_TYPE_NAME, "schl5,wvg_2045,wvg_2045_diff"));
    }

    @Test
    void given_layer_ae_carrying_other_values_for_later_years_when_read_then_each_year_comes_from_its_own_layer() {
        String ae = replaceOnce(
                load(AE_THREE_AREAS),
                "<waermeplanung:wvg_2035>" + PLANNED_2030_TO_2035 + "</waermeplanung:wvg_2035>",
                "<waermeplanung:wvg_2035>Gebiet der dezentralen Versorgung</waermeplanung:wvg_2035>");
        String ab = replaceOnce(
                load(AB_THREE_AREAS),
                "<waermeplanung:wvg_2040>" + PLANNED_2030_TO_2035 + "</waermeplanung:wvg_2040>",
                "<waermeplanung:wvg_2040>Gebiet der dezentralen Versorgung</waermeplanung:wvg_2040>");

        SourceReadResult result =
                sourceServing(Map.of(AE_TYPE_NAME, ae, AB_TYPE_NAME, ab)).read();

        HeatSupplyArea area = areaWithKey(result, KEY_PLANNED_EXTENSION);
        assertThat(statementOf(area, Year.of(2035)).category()).isEqualTo(HeatSupplyCategory.HEAT_NETWORK_PLANNED);
        assertThat(statementOf(area, Year.of(2040)).category()).isEqualTo(HeatSupplyCategory.DECENTRALISED);
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_three_areas_in_both_layers_when_read_then_one_berlin_area_per_key_is_returned_sorted_by_key() {
        SourceReadResult result =
                sourceServing(load(AE_THREE_AREAS), load(AA_THREE_AREAS)).read();

        assertThat(result.areas())
                .extracting(
                        imported -> imported.area().city(),
                        imported -> imported.area().sourceRef())
                .containsExactly(
                        tuple(City.BERLIN, new SourceReference("DS-BER-01", KEY_EXISTING_NETWORK)),
                        tuple(City.BERLIN, new SourceReference("DS-BER-01", KEY_NO_VALUES)),
                        tuple(City.BERLIN, new SourceReference("DS-BER-01", KEY_PLANNED_EXTENSION)));
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_layers_in_unsorted_order_when_read_then_the_areas_are_sorted_by_key() {
        String ae = page(
                load(AE_THREE_AREAS),
                "3",
                List.of(
                        member(load(AE_THREE_AREAS), KEY_PLANNED_EXTENSION),
                        member(load(AE_THREE_AREAS), KEY_EXISTING_NETWORK),
                        member(load(AE_THREE_AREAS), KEY_NO_VALUES)));

        SourceReadResult result = sourceServing(ae, load(AA_THREE_AREAS)).read();

        assertThat(result.areas())
                .extracting(imported -> imported.area().sourceRef().areaKey())
                .containsExactly(KEY_EXISTING_NETWORK, KEY_NO_VALUES, KEY_PLANNED_EXTENSION);
    }

    @Test
    void given_three_areas_when_read_then_each_has_five_statements_status_quo_2025_and_base_years_2030_to_2045() {
        SourceReadResult result =
                sourceServing(load(AE_THREE_AREAS), load(AA_THREE_AREAS)).read();

        assertThat(result.areas())
                .allSatisfy(imported -> assertThat(imported.area().outlook())
                        .extracting(SupplyStatement::kind, SupplyStatement::referenceYear)
                        .containsExactly(
                                tuple(StatementKind.STATUS_QUO, Year.of(2025)),
                                tuple(StatementKind.BASE_YEAR, Year.of(2030)),
                                tuple(StatementKind.BASE_YEAR, Year.of(2035)),
                                tuple(StatementKind.BASE_YEAR, Year.of(2040)),
                                tuple(StatementKind.BASE_YEAR, Year.of(2045))));
    }

    @Test
    void given_an_existing_network_area_when_read_then_all_years_are_existing_and_no_network_kind_is_set() {
        HeatSupplyArea area = areaWithKey(
                sourceServing(load(AE_THREE_AREAS), load(AA_THREE_AREAS)).read(), KEY_EXISTING_NETWORK);

        assertThat(area.outlook())
                .extracting(SupplyStatement::category)
                .containsOnly(HeatSupplyCategory.HEAT_NETWORK_EXISTING)
                .hasSize(5);
        assertThat(area.outlook())
                .allSatisfy(statement -> assertThat(statement.networkKind()).isEmpty());
    }

    @Test
    void
            given_a_planned_extension_area_when_read_then_statements_follow_the_mapping_and_only_2045_has_the_network_kind() {
        HeatSupplyArea area = areaWithKey(
                sourceServing(load(AE_THREE_AREAS), load(AA_THREE_AREAS)).read(), KEY_PLANNED_EXTENSION);

        Optional<ExpectedPeriod> period2030To2035 =
                Optional.of(new ExpectedPeriod(Optional.of(Year.of(2030)), Optional.of(Year.of(2035))));
        assertThat(area.outlook())
                .containsExactly(
                        new SupplyStatement(
                                StatementKind.STATUS_QUO,
                                Year.of(2025),
                                HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                                Optional.of(HeatSupplyQualifier.HIGH_SUITABILITY),
                                Optional.empty(),
                                Optional.empty()),
                        new SupplyStatement(
                                StatementKind.BASE_YEAR,
                                Year.of(2030),
                                HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                                Optional.of(HeatSupplyQualifier.HIGH_SUITABILITY),
                                Optional.empty(),
                                Optional.empty()),
                        new SupplyStatement(
                                StatementKind.BASE_YEAR,
                                Year.of(2035),
                                HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                                Optional.empty(),
                                period2030To2035,
                                Optional.empty()),
                        new SupplyStatement(
                                StatementKind.BASE_YEAR,
                                Year.of(2040),
                                HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                                Optional.empty(),
                                period2030To2035,
                                Optional.empty()),
                        new SupplyStatement(
                                StatementKind.BASE_YEAR,
                                Year.of(2045),
                                HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                                Optional.empty(),
                                period2030To2035,
                                Optional.of(NetworkKind.DISTRICT_HEATING_EXTENSION)));
    }

    @Test
    void given_an_area_without_values_when_read_then_all_years_are_no_information() {
        HeatSupplyArea area = areaWithKey(
                sourceServing(load(AE_THREE_AREAS), load(AA_THREE_AREAS)).read(), KEY_NO_VALUES);

        assertThat(area.outlook())
                .extracting(SupplyStatement::referenceYear, SupplyStatement::category, SupplyStatement::networkKind)
                .containsExactlyElementsOf(BASE_YEARS.stream()
                        .map(year -> tuple(year, HeatSupplyCategory.NO_INFORMATION, Optional.empty()))
                        .toList());
    }

    @Test
    void given_three_areas_when_read_then_each_geometry_is_the_parsed_multipolygon_as_wkb_with_srid_25833()
            throws ParseException {
        String ae = load(AE_THREE_AREAS);
        List<WfsFeature> parsed = parser.parse(ae);

        SourceReadResult result = sourceServing(ae, load(AA_THREE_AREAS)).read();

        assertThat(result.areas()).hasSize(3);
        for (ImportedArea imported : result.areas()) {
            String key = imported.area().sourceRef().areaKey();
            MultiPolygon expected = (MultiPolygon) parsed.stream()
                    .filter(feature -> feature.areaKey().equals(key))
                    .findFirst()
                    .orElseThrow()
                    .geometry()
                    .orElseThrow();
            Geometry decoded = new WKBReader().read(imported.geometry().wkb());
            assertThat(imported.geometry().srid()).isEqualTo(25833);
            assertThat(decoded).isInstanceOf(MultiPolygon.class);
            assertThat(decoded.equalsExact(expected))
                    .as("WKB round trip of %s", key)
                    .isTrue();
            assertThat(decoded.getCoordinate().getZ())
                    .as("2D geometry of %s", key)
                    .isNaN();
        }
    }

    @Test
    void given_an_unknown_supply_value_when_read_then_the_statement_is_unknown_and_an_anomaly_is_reported() {
        String ac = replaceOnce(
                load(AC_THREE_AREAS),
                "<waermeplanung:wvg_2035>" + PLANNED_2030_TO_2035 + "</waermeplanung:wvg_2035>",
                "<waermeplanung:wvg_2035>Wärmenetzgebiet - Erschließungsperspektive nach 2045</waermeplanung:wvg_2035>");

        SourceReadResult result = sourceServing(Map.of(AC_TYPE_NAME, ac)).read();

        SupplyStatement statement2035 = statementOf(areaWithKey(result, KEY_PLANNED_EXTENSION), Year.of(2035));
        assertThat(statement2035.category()).isEqualTo(HeatSupplyCategory.UNKNOWN);
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly(
                        KEY_PLANNED_EXTENSION, "wvg_2035", "Wärmenetzgebiet - Erschließungsperspektive nach 2045"));
    }

    @Test
    void given_an_unknown_diff_value_when_read_then_2045_has_no_network_kind_and_an_anomaly_is_reported() {
        String aa = replaceOnce(
                load(AA_THREE_AREAS), ">" + EXTENSION_2030_TO_2035 + "<", ">Fernwärme-Erweiterungsgebiet nach 2045<");

        SourceReadResult result = sourceServing(load(AE_THREE_AREAS), aa).read();

        HeatSupplyArea area = areaWithKey(result, KEY_PLANNED_EXTENSION);
        assertThat(area.outlook())
                .allSatisfy(statement -> assertThat(statement.networkKind()).isEmpty());
        assertThat(statementOf(area, Year.of(2045)).category()).isEqualTo(HeatSupplyCategory.HEAT_NETWORK_PLANNED);
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly(
                        KEY_PLANNED_EXTENSION, "wvg_2045_diff", "Fernwärme-Erweiterungsgebiet nach 2045"));
    }

    @Test
    void given_empty_value_elements_when_read_then_they_map_to_no_information_without_an_anomaly() {
        String ac = replaceOnce(
                load(AC_THREE_AREAS),
                "<waermeplanung:wvg_2035>" + PLANNED_2030_TO_2035 + "</waermeplanung:wvg_2035>",
                "<waermeplanung:wvg_2035></waermeplanung:wvg_2035>");
        String aa = replaceOnce(
                load(AA_THREE_AREAS),
                "<waermeplanung:wvg_2045_diff>" + EXTENSION_2030_TO_2035 + "</waermeplanung:wvg_2045_diff>",
                "<waermeplanung:wvg_2045_diff></waermeplanung:wvg_2045_diff>");

        SourceReadResult result =
                sourceServing(Map.of(AC_TYPE_NAME, ac, AA_TYPE_NAME, aa)).read();

        HeatSupplyArea area = areaWithKey(result, KEY_PLANNED_EXTENSION);
        assertThat(statementOf(area, Year.of(2035)).category()).isEqualTo(HeatSupplyCategory.NO_INFORMATION);
        assertThat(statementOf(area, Year.of(2045)).networkKind()).isEmpty();
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_a_key_missing_in_layer_aa_when_read_then_the_area_is_imported_without_network_kind_and_reported() {
        String aa = pageWithKeys(load(AA_THREE_AREAS), List.of(KEY_EXISTING_NETWORK, KEY_NO_VALUES));

        SourceReadResult result = sourceServing(load(AE_THREE_AREAS), aa).read();

        assertThat(result.areas())
                .extracting(imported -> imported.area().sourceRef().areaKey())
                .containsExactly(KEY_EXISTING_NETWORK, KEY_NO_VALUES, KEY_PLANNED_EXTENSION);
        HeatSupplyArea area = areaWithKey(result, KEY_PLANNED_EXTENSION);
        assertThat(area.outlook())
                .hasSize(5)
                .allSatisfy(statement -> assertThat(statement.networkKind()).isEmpty());
        assertThat(statementOf(area, Year.of(2045)).category()).isEqualTo(HeatSupplyCategory.NO_INFORMATION);
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly(KEY_PLANNED_EXTENSION, "aa_waermeversorgungsgeb_2045", "missing"));
    }

    @Test
    void given_a_key_missing_in_layer_ad_when_read_then_2030_has_no_information_and_it_is_reported() {
        String ad = pageWithKeys(load(AD_THREE_AREAS), List.of(KEY_EXISTING_NETWORK, KEY_NO_VALUES));

        SourceReadResult result = sourceServing(Map.of(AD_TYPE_NAME, ad)).read();

        HeatSupplyArea area = areaWithKey(result, KEY_PLANNED_EXTENSION);
        assertThat(statementOf(area, Year.of(2030)).category()).isEqualTo(HeatSupplyCategory.NO_INFORMATION);
        assertThat(statementOf(area, Year.of(2035)).category()).isEqualTo(HeatSupplyCategory.HEAT_NETWORK_PLANNED);
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly(KEY_PLANNED_EXTENSION, "ad_waermeversorgungsgeb_2030", "missing"));
    }

    @Test
    void given_a_key_only_in_other_layers_when_read_then_no_area_is_imported_for_it_and_it_is_reported_once() {
        String ae = pageWithKeys(load(AE_THREE_AREAS), List.of(KEY_EXISTING_NETWORK, KEY_PLANNED_EXTENSION));

        SourceReadResult result = sourceServing(ae, load(AA_THREE_AREAS)).read();

        assertThat(result.areas())
                .extracting(imported -> imported.area().sourceRef().areaKey())
                .containsExactly(KEY_EXISTING_NETWORK, KEY_PLANNED_EXTENSION);
        assertThat(result.anomalies())
                .containsExactly(new SourceAnomaly(KEY_NO_VALUES, "ae_waermeversorgungsgeb_2025", "missing"));
    }

    @Test
    void given_several_anomalies_when_read_then_they_are_ordered_by_area_key_and_then_by_field() {
        String ac = replaceOnce(
                load(AC_THREE_AREAS),
                "<waermeplanung:wvg_2035>" + PLANNED_2030_TO_2035 + "</waermeplanung:wvg_2035>",
                "<waermeplanung:wvg_2035>Neue Kategorie</waermeplanung:wvg_2035>");
        String aa = replaceOnce(
                pageWithKeys(load(AA_THREE_AREAS), List.of(KEY_NO_VALUES, KEY_PLANNED_EXTENSION)),
                ">" + EXTENSION_2030_TO_2035 + "<",
                ">Neues Netzgebiet<");

        SourceReadResult result =
                sourceServing(Map.of(AC_TYPE_NAME, ac, AA_TYPE_NAME, aa)).read();

        assertThat(result.anomalies())
                .containsExactly(
                        new SourceAnomaly(KEY_EXISTING_NETWORK, "aa_waermeversorgungsgeb_2045", "missing"),
                        new SourceAnomaly(KEY_PLANNED_EXTENSION, "wvg_2035", "Neue Kategorie"),
                        new SourceAnomaly(KEY_PLANNED_EXTENSION, "wvg_2045_diff", "Neues Netzgebiet"));
    }

    @Test
    void given_an_ae_feature_without_geometry_when_read_then_it_fails() {
        String ae = load(AE_THREE_AREAS).replaceFirst("(?s)\\s*<waermeplanung:geom>.*?</waermeplanung:geom>", "");

        BerlinHeatSupplyAreaSource source = sourceServing(ae, load(AA_THREE_AREAS));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
    }

    @Test
    void given_a_duplicate_key_in_layer_ae_when_read_then_it_fails() {
        String template = load(AE_THREE_AREAS);
        String duplicate = member(template, KEY_EXISTING_NETWORK);
        String ae = page(
                template,
                "4",
                List.of(
                        duplicate,
                        duplicate,
                        member(template, KEY_NO_VALUES),
                        member(template, KEY_PLANNED_EXTENSION)));

        BerlinHeatSupplyAreaSource source = sourceServing(ae, load(AA_THREE_AREAS));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
    }

    @Test
    void given_a_duplicate_key_in_layer_aa_when_read_then_it_fails() {
        String template = load(AA_THREE_AREAS);
        String duplicate = member(template, KEY_NO_VALUES);
        String aa = page(
                template,
                "4",
                List.of(
                        member(template, KEY_EXISTING_NETWORK),
                        duplicate,
                        duplicate,
                        member(template, KEY_PLANNED_EXTENSION)));

        BerlinHeatSupplyAreaSource source = sourceServing(load(AE_THREE_AREAS), aa);

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
    }

    @Test
    void given_layer_aa_answers_with_http_500_when_read_then_it_fails_without_a_partial_result() {
        stub = WfsStubServer.start(request -> AE_TYPE_NAME.equals(request.parameter("TYPENAMES"))
                ? firstPageOnly(load(AE_THREE_AREAS)).apply(request)
                : StubResponse.status(500, "Internal Server Error"));
        BerlinHeatSupplyAreaSource source = source();

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
    }

    @Test
    void given_layer_ae_cannot_be_parsed_when_read_then_it_fails() {
        String complete = load(AE_THREE_AREAS);
        String truncated = complete.substring(0, complete.length() / 2);

        BerlinHeatSupplyAreaSource source = sourceServing(truncated, load(AA_THREE_AREAS));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(source::read);
    }

    @Test
    void given_a_null_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BerlinHeatSupplyAreaSource(null, parser, mapper));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        BerlinWfsClient client = new BerlinWfsClient(BerlinWfsSettings.defaults(), WfsStubServer.httpClient());

        assertThatNullPointerException().isThrownBy(() -> new BerlinHeatSupplyAreaSource(client, null, mapper));
    }

    @Test
    void given_a_null_mapper_when_created_then_it_fails() {
        BerlinWfsClient client = new BerlinWfsClient(BerlinWfsSettings.defaults(), WfsStubServer.httpClient());

        assertThatNullPointerException().isThrownBy(() -> new BerlinHeatSupplyAreaSource(client, parser, null));
    }

    /** Serves the given bodies for layers ae and aa and the recorded responses for ad, ac and ab. */
    private BerlinHeatSupplyAreaSource sourceServing(String aeBody, String aaBody) {
        return sourceServing(Map.of(AE_TYPE_NAME, aeBody, AA_TYPE_NAME, aaBody));
    }

    /**
     * Starts a stub that serves each layer's body as its only page: the given bodies replace the recorded
     * responses of the named layers.
     */
    private BerlinHeatSupplyAreaSource sourceServing(Map<String, String> replacedLayers) {
        Map<String, String> bodies = new HashMap<>(Map.of(
                AE_TYPE_NAME, load(AE_THREE_AREAS),
                AD_TYPE_NAME, load(AD_THREE_AREAS),
                AC_TYPE_NAME, load(AC_THREE_AREAS),
                AB_TYPE_NAME, load(AB_THREE_AREAS),
                AA_TYPE_NAME, load(AA_THREE_AREAS)));
        bodies.putAll(replacedLayers);
        stub = WfsStubServer.start(request ->
                firstPageOnly(bodies.get(request.parameter("TYPENAMES"))).apply(request));
        return source();
    }

    private BerlinHeatSupplyAreaSource source() {
        BerlinWfsClient client = new BerlinWfsClient(
                new BerlinWfsSettings(stub.baseUrl(), 5_000, Duration.ofSeconds(5)), WfsStubServer.httpClient());
        return new BerlinHeatSupplyAreaSource(client, parser, mapper);
    }

    /** Serves the body for STARTINDEX=0 and an empty page with the same numberMatched for any later index. */
    private static Function<StubRequest, StubResponse> firstPageOnly(String body) {
        return request -> request.startIndex() == 0 ? StubResponse.ok(body) : StubResponse.ok(emptyPageLike(body));
    }

    private static String emptyPageLike(String body) {
        Matcher matcher = NUMBER_MATCHED.matcher(body);
        String numberMatched = matcher.find() ? matcher.group(1) : "0";
        return page(load(AA_THREE_AREAS), numberMatched, List.of());
    }

    private static HeatSupplyArea areaWithKey(SourceReadResult result, String areaKey) {
        return result.areas().stream()
                .map(ImportedArea::area)
                .filter(area -> area.sourceRef().areaKey().equals(areaKey))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no area with key " + areaKey));
    }

    private static SupplyStatement statementOf(HeatSupplyArea area, Year year) {
        return area.outlook().stream()
                .filter(statement -> statement.referenceYear().equals(year))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no statement for " + year));
    }
}
