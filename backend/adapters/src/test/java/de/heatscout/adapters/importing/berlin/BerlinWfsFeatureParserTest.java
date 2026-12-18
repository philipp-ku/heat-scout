package de.heatscout.adapters.importing.berlin;

import static de.heatscout.adapters.importing.berlin.WfsFixtures.AA_PAGE_WITH_NEXT;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AA_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AE_MULTIPART_WITH_HOLES;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.AE_THREE_AREAS;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.KEY_EXISTING_NETWORK;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.KEY_MULTIPART;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.KEY_NO_VALUES;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.KEY_PLANNED_EXTENSION;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.load;
import static de.heatscout.adapters.importing.berlin.WfsFixtures.replaceOnce;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import de.heatscout.usecases.importing.HeatSupplySourceException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;

class BerlinWfsFeatureParserTest {

    private static final String BERLIN_SRS =
            "srsName=\"urn:ogc:def:crs:EPSG::25833\" gml:id=\"ae_waermeversorgungsgeb_2025.";
    private static final String BESTAND = "Wärmenetzgebiet - Bestand";
    private static final String HIGH_SUITABILITY = "Prüfgebiet - hohe Wärmenetzeignung";
    private static final String PLANNED_2030_TO_2035 =
            "Wärmenetzgebiet - Erschließungsperspektive zwischen 2030 und 2035";

    private final BerlinWfsFeatureParser parser = new BerlinWfsFeatureParser();

    @Test
    void given_the_recorded_ae_page_when_parsed_then_the_three_areas_are_read_in_document_order() {
        List<BerlinWfsFeature> features = parser.parse(load(AE_THREE_AREAS));

        assertThat(features)
                .extracting(BerlinWfsFeature::areaKey)
                .containsExactly(KEY_EXISTING_NETWORK, KEY_NO_VALUES, KEY_PLANNED_EXTENSION);
    }

    @Test
    void given_an_area_with_values_for_all_base_years_when_parsed_then_each_wvg_attribute_is_read() {
        BerlinWfsFeature feature = featureWithKey(parser.parse(load(AE_THREE_AREAS)), KEY_EXISTING_NETWORK);

        assertThat(feature.values())
                .contains(
                        Map.entry("wvg_2025", BESTAND),
                        Map.entry("wvg_2030", BESTAND),
                        Map.entry("wvg_2035", BESTAND),
                        Map.entry("wvg_2040", BESTAND),
                        Map.entry("wvg_2045", BESTAND));
    }

    @Test
    void given_an_area_with_changing_values_when_parsed_then_each_year_keeps_its_own_value() {
        BerlinWfsFeature feature = featureWithKey(parser.parse(load(AE_THREE_AREAS)), KEY_PLANNED_EXTENSION);

        assertThat(feature.value("wvg_2025")).contains(HIGH_SUITABILITY);
        assertThat(feature.value("wvg_2030")).contains(HIGH_SUITABILITY);
        assertThat(feature.value("wvg_2035")).contains(PLANNED_2030_TO_2035);
        assertThat(feature.value("wvg_2040")).contains(PLANNED_2030_TO_2035);
        assertThat(feature.value("wvg_2045")).contains(PLANNED_2030_TO_2035);
    }

    @Test
    void given_an_area_without_wvg_elements_when_parsed_then_no_wvg_attribute_is_in_the_values() {
        BerlinWfsFeature feature = featureWithKey(parser.parse(load(AE_THREE_AREAS)), KEY_NO_VALUES);

        assertThat(feature.values().keySet()).noneMatch(name -> name.startsWith("wvg_"));
        assertThat(feature.value("wvg_2025")).isEmpty();
    }

    @Test
    void given_the_recorded_ae_page_when_parsed_then_area_key_and_geometry_are_not_part_of_the_values() {
        List<BerlinWfsFeature> features = parser.parse(load(AE_THREE_AREAS));

        assertThat(features).allSatisfy(feature -> assertThat(feature.values()).doesNotContainKeys("schl5", "geom"));
    }

    @Test
    void given_a_single_polygon_area_when_parsed_then_its_geometry_is_a_multipolygon_in_epsg_25833() {
        BerlinWfsFeature feature = featureWithKey(parser.parse(load(AE_THREE_AREAS)), KEY_EXISTING_NETWORK);

        MultiPolygon geometry = feature.geometry().orElseThrow();
        Polygon polygon = (Polygon) geometry.getGeometryN(0);
        assertThat(geometry.getSRID()).isEqualTo(25833);
        assertThat(geometry.getNumGeometries()).isEqualTo(1);
        assertThat(polygon.getExteriorRing().getNumPoints()).isEqualTo(9);
        assertThat(polygon.getNumInteriorRing()).isZero();
        assertThat(polygon.getExteriorRing().getCoordinateN(0))
                .isEqualTo(new Coordinate(389842.35159995, 5821905.77169966));
    }

    @Test
    void given_every_recorded_ae_area_when_parsed_then_each_has_a_geometry() {
        List<BerlinWfsFeature> features = parser.parse(load(AE_THREE_AREAS));

        assertThat(features)
                .allSatisfy(feature -> assertThat(feature.geometry()).isPresent());
    }

    @Test
    void given_a_multipart_area_with_holes_when_parsed_then_all_polygons_and_rings_are_kept() {
        List<BerlinWfsFeature> features = parser.parse(load(AE_MULTIPART_WITH_HOLES));

        assertThat(features).extracting(BerlinWfsFeature::areaKey).containsExactly(KEY_MULTIPART);
        MultiPolygon geometry = features.getFirst().geometry().orElseThrow();
        assertThat(geometry.getSRID()).isEqualTo(25833);
        assertThat(geometry.getNumGeometries()).isEqualTo(3);
        Polygon first = (Polygon) geometry.getGeometryN(0);
        Polygon second = (Polygon) geometry.getGeometryN(1);
        Polygon third = (Polygon) geometry.getGeometryN(2);
        assertThat(first.getExteriorRing().getNumPoints()).isEqualTo(11);
        assertThat(first.getNumInteriorRing()).isZero();
        assertThat(second.getExteriorRing().getNumPoints()).isEqualTo(7);
        assertThat(second.getNumInteriorRing()).isZero();
        assertThat(third.getExteriorRing().getNumPoints()).isEqualTo(139);
        assertThat(third.getNumInteriorRing()).isEqualTo(3);
        assertThat(List.of(third.getInteriorRingN(0), third.getInteriorRingN(1), third.getInteriorRingN(2)))
                .extracting(LineString::getNumPoints)
                .containsExactly(9, 6, 9);
    }

    @Test
    void given_a_multipart_area_when_parsed_then_coordinates_are_exactly_easting_then_northing_from_the_pos_list() {
        MultiPolygon geometry = parser.parse(load(AE_MULTIPART_WITH_HOLES))
                .getFirst()
                .geometry()
                .orElseThrow();

        Coordinate first =
                ((Polygon) geometry.getGeometryN(0)).getExteriorRing().getCoordinateN(0);
        assertThat(first.getX()).isEqualTo(391265.88369996);
        assertThat(first.getY()).isEqualTo(5834056.85469967);
        Coordinate firstOfHole =
                ((Polygon) geometry.getGeometryN(2)).getInteriorRingN(0).getCoordinateN(0);
        assertThat(firstOfHole).isEqualTo(new Coordinate(391381.41909996, 5834208.32009967));
    }

    @Test
    void given_the_recorded_aa_page_when_parsed_then_features_have_no_geometry_and_their_2045_and_diff_values() {
        List<BerlinWfsFeature> features = parser.parse(load(AA_THREE_AREAS));

        assertThat(features)
                .extracting(BerlinWfsFeature::areaKey)
                .containsExactly(KEY_EXISTING_NETWORK, KEY_NO_VALUES, KEY_PLANNED_EXTENSION);
        assertThat(features)
                .allSatisfy(feature -> assertThat(feature.geometry()).isEmpty());
        assertThat(features.get(0).values())
                .containsOnly(
                        Map.entry("wvg_2045", BESTAND), Map.entry("wvg_2045_diff", "Fernwärmebestandsgebiet (2025)"));
        assertThat(features.get(1).values()).isEmpty();
        assertThat(features.get(2).values())
                .containsOnly(
                        Map.entry("wvg_2045", PLANNED_2030_TO_2035),
                        Map.entry("wvg_2045_diff", "Fernwärme-Erweiterungsgebiet zwischen 2030 und 2035"));
    }

    @Test
    void given_a_recorded_page_with_paging_attributes_when_parsed_then_its_two_features_are_read() {
        List<BerlinWfsFeature> features = parser.parse(load(AA_PAGE_WITH_NEXT));

        assertThat(features)
                .extracting(BerlinWfsFeature::areaKey)
                .containsExactly("0100980011000300", "0100980021000200");
    }

    @Test
    void given_a_value_with_surrounding_whitespace_when_parsed_then_it_is_trimmed() {
        String xml = replaceOnce(
                load(AA_THREE_AREAS),
                ">Fernwärme-Erweiterungsgebiet zwischen 2030 und 2035<",
                ">\n        Fernwärme-Erweiterungsgebiet zwischen 2030 und 2035  \n      <");

        BerlinWfsFeature feature = featureWithKey(parser.parse(xml), KEY_PLANNED_EXTENSION);

        assertThat(feature.value("wvg_2045_diff")).contains("Fernwärme-Erweiterungsgebiet zwischen 2030 und 2035");
    }

    @ParameterizedTest
    @ValueSource(strings = {"EPSG:25833", "http://www.opengis.net/def/crs/EPSG/0/25833"})
    void given_another_notation_of_epsg_25833_when_parsed_then_the_geometry_is_accepted(String srsName) {
        String xml = load(AE_MULTIPART_WITH_HOLES)
                .replace(BERLIN_SRS, "srsName=\"" + srsName + "\" gml:id=\"ae_waermeversorgungsgeb_2025.");

        MultiPolygon geometry = parser.parse(xml).getFirst().geometry().orElseThrow();

        assertThat(geometry.getSRID()).isEqualTo(25833);
        assertThat(geometry.getNumGeometries()).isEqualTo(3);
    }

    @ParameterizedTest
    @ValueSource(strings = {"urn:ogc:def:crs:EPSG::4326", "urn:ogc:def:crs:EPSG::25832", "EPSG:4326"})
    void given_a_geometry_in_a_foreign_crs_when_parsed_then_it_fails(String srsName) {
        String xml = load(AE_MULTIPART_WITH_HOLES)
                .replace(BERLIN_SRS, "srsName=\"" + srsName + "\" gml:id=\"ae_waermeversorgungsgeb_2025.");

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
    }

    @Test
    void given_truncated_xml_when_parsed_then_it_fails() {
        String complete = load(AE_THREE_AREAS);
        String truncated = complete.substring(0, complete.length() / 2);

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(truncated));
    }

    @Test
    void given_a_feature_without_area_key_when_parsed_then_it_fails() {
        String xml = replaceOnce(
                load(AA_THREE_AREAS), "      <waermeplanung:schl5>0100988021000000</waermeplanung:schl5>\n", "");

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
    }

    @Test
    void given_a_feature_with_a_blank_area_key_when_parsed_then_it_fails() {
        String xml = replaceOnce(
                load(AA_THREE_AREAS),
                "<waermeplanung:schl5>0100988021000000</waermeplanung:schl5>",
                "<waermeplanung:schl5>  </waermeplanung:schl5>");

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
    }

    @Test
    void given_an_unreadable_geometry_when_parsed_then_it_fails() {
        String xml = load(AE_MULTIPART_WITH_HOLES)
                .replace("<gml:posList>391281.89629996 5834105.12929967", "<gml:posList>not-a-number 5834105.12929967");

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
    }

    @Test
    void given_empty_value_elements_when_parsed_then_they_are_left_out_like_absent_values() {
        String ae = replaceOnce(
                load(AE_THREE_AREAS),
                "<waermeplanung:wvg_2030>" + BESTAND + "</waermeplanung:wvg_2030>",
                "<waermeplanung:wvg_2030></waermeplanung:wvg_2030>");
        String xml = replaceOnce(
                ae,
                "<waermeplanung:wvg_2035>" + BESTAND + "</waermeplanung:wvg_2035>",
                "<waermeplanung:wvg_2035> </waermeplanung:wvg_2035>");

        BerlinWfsFeature feature = featureWithKey(parser.parse(xml), KEY_EXISTING_NETWORK);

        assertThat(feature.values()).doesNotContainKeys("wvg_2030", "wvg_2035").containsEntry("wvg_2040", BESTAND);
    }

    @Test
    void given_an_empty_geometry_element_when_parsed_then_it_fails() {
        String xml = load(AE_MULTIPART_WITH_HOLES)
                .replaceAll("(?s)<waermeplanung:geom>.*</waermeplanung:geom>", "<waermeplanung:geom/>");

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
    }

    @Test
    void given_a_schema_location_pointing_to_a_server_when_parsed_then_the_server_is_not_contacted() {
        try (WfsStubServer schemaServer =
                WfsStubServer.start(request -> WfsStubServer.StubResponse.ok("<xs:schema/>"))) {
            String schemaUrl = schemaServer.baseUrl().toString();
            String xml = load(AE_THREE_AREAS)
                    .replace("http://schemas.opengis.net/", schemaUrl + "/")
                    .replace("https://gdi.berlin.de/services/wfs/waermeplanung", schemaUrl);

            List<BerlinWfsFeature> features = parser.parse(xml);

            assertThat(features).hasSize(3);
            assertThat(schemaServer.requests()).isEmpty();
        }
    }

    private static BerlinWfsFeature featureWithKey(List<BerlinWfsFeature> features, String areaKey) {
        return features.stream()
                .filter(feature -> feature.areaKey().equals(areaKey))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no feature with key " + areaKey));
    }
}
