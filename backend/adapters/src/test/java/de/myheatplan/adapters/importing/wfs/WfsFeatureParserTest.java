package de.myheatplan.adapters.importing.wfs;

import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AA_PAGE_WITH_NEXT;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AA_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AE_MULTIPART_WITH_HOLES;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.AE_THREE_AREAS;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_EXISTING_NETWORK;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_MULTIPART;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_NO_VALUES;
import static de.myheatplan.adapters.importing.berlin.WfsFixtures.KEY_PLANNED_EXTENSION;
import static de.myheatplan.adapters.importing.wfs.WfsXml.replaceOnce;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import de.myheatplan.adapters.importing.berlin.BerlinAddressWfsFixtures;
import de.myheatplan.adapters.importing.berlin.WfsFixtures;
import de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.xml.namespace.QName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;

class WfsFeatureParserTest {

    private static WfsFeature featureWithKey(List<WfsFeature> features, String areaKey) {
        return features.stream()
                .filter(feature -> feature.areaKey().equals(areaKey))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no feature with key " + areaKey));
    }

    private static InputStream streamOf(String xml) {
        return new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));
    }

    /** Parses the document as a stream and collects the features in the order the consumer receives them. */
    private static List<WfsFeature> parseStreaming(WfsFeatureParser parser, String xml) {
        List<WfsFeature> received = new ArrayList<>();
        parser.parse(streamOf(xml), received::add);
        return received;
    }

    /** Cases of the former BerlinWfsFeatureParserTest, with the Berlin configuration. */
    @Nested
    class BerlinConfiguration {

        private static final String BERLIN_SRS =
                "srsName=\"urn:ogc:def:crs:EPSG::25833\" gml:id=\"ae_waermeversorgungsgeb_2025.";
        private static final String BESTAND = "Wärmenetzgebiet - Bestand";
        private static final String HIGH_SUITABILITY = "Prüfgebiet - hohe Wärmenetzeignung";
        private static final String PLANNED_2030_TO_2035 =
                "Wärmenetzgebiet - Erschließungsperspektive zwischen 2030 und 2035";

        private final WfsFeatureParser parser = new WfsFeatureParser("waermeplanung", "schl5", "geom", 25833);

        private String load(String fileName) {
            return WfsFixtures.load(fileName);
        }

        @Test
        void given_the_recorded_ae_page_when_parsed_then_the_three_areas_are_read_in_document_order() {
            List<WfsFeature> features = parser.parse(load(AE_THREE_AREAS));

            assertThat(features)
                    .extracting(WfsFeature::areaKey)
                    .containsExactly(KEY_EXISTING_NETWORK, KEY_NO_VALUES, KEY_PLANNED_EXTENSION);
        }

        @Test
        void given_an_area_with_values_for_all_base_years_when_parsed_then_each_wvg_attribute_is_read() {
            WfsFeature feature = featureWithKey(parser.parse(load(AE_THREE_AREAS)), KEY_EXISTING_NETWORK);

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
            WfsFeature feature = featureWithKey(parser.parse(load(AE_THREE_AREAS)), KEY_PLANNED_EXTENSION);

            assertThat(feature.value("wvg_2025")).contains(HIGH_SUITABILITY);
            assertThat(feature.value("wvg_2030")).contains(HIGH_SUITABILITY);
            assertThat(feature.value("wvg_2035")).contains(PLANNED_2030_TO_2035);
            assertThat(feature.value("wvg_2040")).contains(PLANNED_2030_TO_2035);
            assertThat(feature.value("wvg_2045")).contains(PLANNED_2030_TO_2035);
        }

        @Test
        void given_an_area_without_wvg_elements_when_parsed_then_no_wvg_attribute_is_in_the_values() {
            WfsFeature feature = featureWithKey(parser.parse(load(AE_THREE_AREAS)), KEY_NO_VALUES);

            assertThat(feature.values().keySet()).noneMatch(name -> name.startsWith("wvg_"));
            assertThat(feature.value("wvg_2025")).isEmpty();
        }

        @Test
        void given_the_recorded_ae_page_when_parsed_then_area_key_and_geometry_are_not_part_of_the_values() {
            List<WfsFeature> features = parser.parse(load(AE_THREE_AREAS));

            assertThat(features)
                    .allSatisfy(feature -> assertThat(feature.values()).doesNotContainKeys("schl5", "geom"));
        }

        @Test
        void given_a_single_polygon_area_when_parsed_then_its_geometry_is_a_multipolygon_in_epsg_25833() {
            WfsFeature feature = featureWithKey(parser.parse(load(AE_THREE_AREAS)), KEY_EXISTING_NETWORK);

            MultiPolygon geometry = (MultiPolygon) feature.geometry().orElseThrow();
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
            List<WfsFeature> features = parser.parse(load(AE_THREE_AREAS));

            assertThat(features)
                    .allSatisfy(feature -> assertThat(feature.geometry()).isPresent());
        }

        @Test
        void given_a_multipart_area_with_holes_when_parsed_then_all_polygons_and_rings_are_kept() {
            List<WfsFeature> features = parser.parse(load(AE_MULTIPART_WITH_HOLES));

            assertThat(features).extracting(WfsFeature::areaKey).containsExactly(KEY_MULTIPART);
            MultiPolygon geometry =
                    (MultiPolygon) features.getFirst().geometry().orElseThrow();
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
            MultiPolygon geometry = (MultiPolygon) parser.parse(load(AE_MULTIPART_WITH_HOLES))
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
            List<WfsFeature> features = parser.parse(load(AA_THREE_AREAS));

            assertThat(features)
                    .extracting(WfsFeature::areaKey)
                    .containsExactly(KEY_EXISTING_NETWORK, KEY_NO_VALUES, KEY_PLANNED_EXTENSION);
            assertThat(features)
                    .allSatisfy(feature -> assertThat(feature.geometry()).isEmpty());
            assertThat(features.get(0).values())
                    .containsOnly(
                            Map.entry("wvg_2045", BESTAND),
                            Map.entry("wvg_2045_diff", "Fernwärmebestandsgebiet (2025)"));
            assertThat(features.get(1).values()).isEmpty();
            assertThat(features.get(2).values())
                    .containsOnly(
                            Map.entry("wvg_2045", PLANNED_2030_TO_2035),
                            Map.entry("wvg_2045_diff", "Fernwärme-Erweiterungsgebiet zwischen 2030 und 2035"));
        }

        @Test
        void given_a_recorded_page_with_paging_attributes_when_parsed_then_its_two_features_are_read() {
            List<WfsFeature> features = parser.parse(load(AA_PAGE_WITH_NEXT));

            assertThat(features)
                    .extracting(WfsFeature::areaKey)
                    .containsExactly("0100980011000300", "0100980021000200");
        }

        @Test
        void given_a_value_with_surrounding_whitespace_when_parsed_then_it_is_trimmed() {
            String xml = replaceOnce(
                    load(AA_THREE_AREAS),
                    ">Fernwärme-Erweiterungsgebiet zwischen 2030 und 2035<",
                    ">\n        Fernwärme-Erweiterungsgebiet zwischen 2030 und 2035  \n      <");

            WfsFeature feature = featureWithKey(parser.parse(xml), KEY_PLANNED_EXTENSION);

            assertThat(feature.value("wvg_2045_diff")).contains("Fernwärme-Erweiterungsgebiet zwischen 2030 und 2035");
        }

        @ParameterizedTest
        @ValueSource(strings = {"EPSG:25833", "http://www.opengis.net/def/crs/EPSG/0/25833"})
        void given_another_notation_of_epsg_25833_when_parsed_then_the_geometry_is_accepted(String srsName) {
            String xml = load(AE_MULTIPART_WITH_HOLES)
                    .replace(BERLIN_SRS, "srsName=\"" + srsName + "\" gml:id=\"ae_waermeversorgungsgeb_2025.");

            MultiPolygon geometry =
                    (MultiPolygon) parser.parse(xml).getFirst().geometry().orElseThrow();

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
                    .replace(
                            "<gml:posList>391281.89629996 5834105.12929967",
                            "<gml:posList>not-a-number 5834105.12929967");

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

            WfsFeature feature = featureWithKey(parser.parse(xml), KEY_EXISTING_NETWORK);

            assertThat(feature.values())
                    .doesNotContainKeys("wvg_2030", "wvg_2035")
                    .containsEntry("wvg_2040", BESTAND);
        }

        @Test
        void given_an_empty_geometry_element_when_parsed_then_it_fails() {
            String xml = load(AE_MULTIPART_WITH_HOLES)
                    .replaceAll("(?s)<waermeplanung:geom>.*</waermeplanung:geom>", "<waermeplanung:geom/>");

            assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
        }

        @ParameterizedTest
        @ValueSource(strings = {AE_THREE_AREAS, AE_MULTIPART_WITH_HOLES, AA_THREE_AREAS, AA_PAGE_WITH_NEXT})
        void given_a_recorded_berlin_response_as_a_stream_when_parsed_then_the_consumer_gets_the_same_features_in_order(
                String fileName) {
            String xml = load(fileName);
            List<WfsFeature> fromString = parser.parse(xml);

            List<WfsFeature> fromStream = parseStreaming(parser, xml);

            assertThat(fromString).as("precondition: fixture has features").isNotEmpty();
            assertThat(fromStream).containsExactlyElementsOf(fromString);
            assertThat(fromStream)
                    .allSatisfy(feature -> feature.geometry()
                            .ifPresent(
                                    geometry -> assertThat(geometry.getSRID()).isEqualTo(25833)));
        }

        @Test
        void given_a_schema_location_pointing_to_a_server_when_parsed_then_the_server_is_not_contacted() {
            try (WfsStubServer schemaServer =
                    WfsStubServer.start(request -> WfsStubServer.StubResponse.ok("<xs:schema/>"))) {
                String schemaUrl = schemaServer.baseUrl().toString();
                String xml = load(AE_THREE_AREAS)
                        .replace("http://schemas.opengis.net/", schemaUrl + "/")
                        .replace("https://gdi.berlin.de/services/wfs/waermeplanung", schemaUrl);

                List<WfsFeature> features = parser.parse(xml);

                assertThat(features).hasSize(3);
                assertThat(schemaServer.requests()).isEmpty();
            }
        }
    }

    /** DS-HH-04: namespace declared on each feature element, key gebietseinheit, EPSG:25832. */
    @Nested
    class HamburgConfiguration {

        private static final String HAMBURG_NAMESPACE = "https://registry.gdi-de.org/id/de.hh.up";
        private static final String MULTI_SURFACE_SRS = "(<gml:MultiSurface [^>]*)srsName=\"EPSG:25832\"";

        private final WfsFeatureParser parser =
                new WfsFeatureParser(HAMBURG_NAMESPACE, "gebietseinheit", "geom", 25832);

        private String load(String fileName) {
            return HamburgWfsFixtures.load(fileName);
        }

        @Test
        void given_the_namespace_declared_only_on_the_feature_elements_when_parsed_then_all_eight_areas_are_read() {
            String xml = load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE);
            String rootElement = xml.substring(xml.indexOf("<wfs:FeatureCollection"), xml.indexOf("<wfs:member>"));
            assertThat(rootElement)
                    .as("precondition: root declares no de.hh.up prefix")
                    .doesNotContain("xmlns:de.hh.up");
            assertThat(WfsXml.members(xml))
                    .as("precondition: each feature element declares it")
                    .hasSize(8)
                    .allSatisfy(member -> assertThat(member)
                            .contains("<de.hh.up:zielszenario xmlns:de.hh.up=\"" + HAMBURG_NAMESPACE + "\""));

            List<WfsFeature> features = parser.parse(xml);

            assertThat(features)
                    .extracting(WfsFeature::areaKey)
                    .containsExactlyElementsOf(HamburgWfsFixtures.KEYS_IN_DOCUMENT_ORDER);
        }

        @Test
        void given_one_area_per_recommendation_when_parsed_then_each_has_its_recorded_empfehlung() {
            List<WfsFeature> features = parser.parse(load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE));

            assertThat(features)
                    .extracting(WfsFeature::areaKey, feature -> feature.value("empfehlung"))
                    .containsExactly(
                            tuple(HamburgWfsFixtures.KEY_DECENTRALISED, Optional.of(HamburgWfsFixtures.DECENTRALISED)),
                            tuple(
                                    HamburgWfsFixtures.KEY_EQUALLY_SUITED,
                                    Optional.of(HamburgWfsFixtures.EQUALLY_SUITED)),
                            tuple(
                                    HamburgWfsFixtures.KEY_EXPANSION_FROM_2030,
                                    Optional.of(HamburgWfsFixtures.EXPANSION_FROM_2030)),
                            tuple(
                                    HamburgWfsFixtures.KEY_EXPANSION_FROM_2026,
                                    Optional.of(HamburgWfsFixtures.EXPANSION_FROM_2026)),
                            tuple(
                                    HamburgWfsFixtures.KEY_EXISTING_NETWORK,
                                    Optional.of(HamburgWfsFixtures.EXISTING_NETWORK)),
                            tuple(
                                    HamburgWfsFixtures.KEY_OWN_INITIATIVE,
                                    Optional.of(HamburgWfsFixtures.OWN_INITIATIVE)),
                            tuple(
                                    HamburgWfsFixtures.KEY_EXPANSION_FROM_2035,
                                    Optional.of(HamburgWfsFixtures.EXPANSION_FROM_2035)),
                            tuple(HamburgWfsFixtures.KEY_WITHOUT_RECOMMENDATION, Optional.empty()));
        }

        @Test
        void given_an_area_with_operator_proposal_when_parsed_then_all_its_simple_attributes_are_read() {
            WfsFeature feature = featureWithKey(
                    parser.parse(load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE)),
                    HamburgWfsFixtures.KEY_EXPANSION_FROM_2030);

            assertThat(feature.values().keySet())
                    .containsExactlyInAnyOrder(
                            "empfehlung",
                            "betreiber_vorschlag",
                            "link_betreiber_a",
                            "kommentar",
                            "link_building_website",
                            "weitere_infos",
                            "faq",
                            "farbcode",
                            "transparenz",
                            "objectid");
            assertThat(feature.values())
                    .contains(
                            Map.entry("betreiber_vorschlag", "Hamburger Energiewerke GmbH"),
                            Map.entry("link_betreiber_a", "https://www.hausanschluss-hamburg.de/kunde/fernwaerme"),
                            Map.entry("farbcode", "#fcae91"),
                            Map.entry("objectid", "554"));
        }

        @Test
        void given_the_urban_development_area_without_empfehlung_when_parsed_then_it_has_no_empfehlung_value() {
            WfsFeature feature = featureWithKey(
                    parser.parse(load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE)),
                    HamburgWfsFixtures.KEY_WITHOUT_RECOMMENDATION);

            assertThat(feature.value("empfehlung")).isEmpty();
            assertThat(feature.values())
                    .doesNotContainKeys("gebietseinheit", "geom")
                    .contains(Map.entry("farbcode_schraffur", "#333333"), Map.entry("objectid", "26160"));
            assertThat(feature.geometry()).isPresent();
        }

        @Test
        void given_one_area_per_recommendation_when_parsed_then_each_geometry_is_one_polygon_in_epsg_25832() {
            List<WfsFeature> features = parser.parse(load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE));

            assertThat(features).hasSize(8).allSatisfy(feature -> {
                MultiPolygon geometry = (MultiPolygon) feature.geometry().orElseThrow();
                assertThat(geometry.getSRID()).isEqualTo(25832);
                assertThat(geometry.getNumGeometries()).isEqualTo(1);
                assertThat(((Polygon) geometry.getGeometryN(0)).getNumInteriorRing())
                        .isZero();
            });
        }

        @Test
        void
                given_a_single_polygon_area_when_parsed_then_its_coordinates_are_easting_then_northing_from_the_pos_list() {
            WfsFeature feature = featureWithKey(
                    parser.parse(load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE)),
                    HamburgWfsFixtures.KEY_DECENTRALISED);

            LineString exterior = ((Polygon) feature.geometry().orElseThrow().getGeometryN(0)).getExteriorRing();
            assertThat(exterior.getNumPoints()).isEqualTo(5);
            assertThat(exterior.getCoordinateN(0)).isEqualTo(new Coordinate(576287.766, 5944400.103));
            assertThat(exterior.getCoordinateN(1)).isEqualTo(new Coordinate(576258.364, 5944395.617));
        }

        @Test
        void given_the_recorded_multipart_area_when_parsed_then_both_polygons_are_kept() {
            List<WfsFeature> features = parser.parse(load(HamburgWfsFixtures.TARGET_MULTIPART));

            assertThat(features).extracting(WfsFeature::areaKey).containsExactly(HamburgWfsFixtures.KEY_MULTIPART);
            MultiPolygon geometry =
                    (MultiPolygon) features.getFirst().geometry().orElseThrow();
            assertThat(geometry.getSRID()).isEqualTo(25832);
            assertThat(geometry.getNumGeometries()).isEqualTo(2);
            Polygon first = (Polygon) geometry.getGeometryN(0);
            Polygon second = (Polygon) geometry.getGeometryN(1);
            assertThat(first.getExteriorRing().getNumPoints()).isEqualTo(22);
            assertThat(first.getNumInteriorRing()).isZero();
            assertThat(first.getExteriorRing().getCoordinateN(0)).isEqualTo(new Coordinate(556997.553, 5931704.607));
            assertThat(second.getExteriorRing().getNumPoints()).isEqualTo(21);
            assertThat(second.getNumInteriorRing()).isZero();
            assertThat(second.getExteriorRing().getCoordinateN(0)).isEqualTo(new Coordinate(556985.320, 5931515.856));
        }

        @Test
        void given_the_recorded_area_with_a_hole_when_parsed_then_the_interior_ring_is_kept() {
            List<WfsFeature> features = parser.parse(load(HamburgWfsFixtures.TARGET_WITH_HOLE));

            assertThat(features).extracting(WfsFeature::areaKey).containsExactly(HamburgWfsFixtures.KEY_WITH_HOLE);
            MultiPolygon geometry =
                    (MultiPolygon) features.getFirst().geometry().orElseThrow();
            assertThat(geometry.getSRID()).isEqualTo(25832);
            assertThat(geometry.getNumGeometries()).isEqualTo(1);
            Polygon polygon = (Polygon) geometry.getGeometryN(0);
            assertThat(polygon.getExteriorRing().getNumPoints()).isEqualTo(20);
            assertThat(polygon.getExteriorRing().getCoordinateN(0)).isEqualTo(new Coordinate(581832.168, 5923065.641));
            assertThat(polygon.getNumInteriorRing()).isEqualTo(1);
            assertThat(polygon.getInteriorRingN(0).getNumPoints()).isEqualTo(4);
            assertThat(polygon.getInteriorRingN(0).getCoordinateN(0))
                    .isEqualTo(new Coordinate(581775.866, 5923096.471));
        }

        @ParameterizedTest
        @ValueSource(strings = {"urn:ogc:def:crs:EPSG::25832", "http://www.opengis.net/def/crs/EPSG/0/25832"})
        void given_another_notation_of_epsg_25832_when_parsed_then_the_geometry_is_accepted(String srsName) {
            String xml = withMultiSurfaceSrs(load(HamburgWfsFixtures.TARGET_MULTIPART), "srsName=\"" + srsName + "\"");

            MultiPolygon geometry =
                    (MultiPolygon) parser.parse(xml).getFirst().geometry().orElseThrow();

            assertThat(geometry.getSRID()).isEqualTo(25832);
            assertThat(geometry.getNumGeometries()).isEqualTo(2);
        }

        @ParameterizedTest
        @ValueSource(strings = {"EPSG:25833", "urn:ogc:def:crs:EPSG::25833", "urn:ogc:def:crs:EPSG::4326", "EPSG:4326"})
        void given_a_geometry_in_a_foreign_crs_when_parsed_then_it_fails(String srsName) {
            String xml = withMultiSurfaceSrs(load(HamburgWfsFixtures.TARGET_MULTIPART), "srsName=\"" + srsName + "\"");

            assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
        }

        @Test
        void given_a_geometry_without_srs_name_when_parsed_then_it_fails() {
            String xml = withMultiSurfaceSrs(load(HamburgWfsFixtures.TARGET_MULTIPART), "");

            assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
        }

        @Test
        void given_a_feature_without_gebietseinheit_when_parsed_then_it_fails() {
            String xml = replaceOnce(
                    load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE),
                    "      <de.hh.up:gebietseinheit>EBG0010</de.hh.up:gebietseinheit>\n",
                    "");

            assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
        }

        @Test
        void given_a_feature_with_a_blank_gebietseinheit_when_parsed_then_it_fails() {
            String xml = replaceOnce(
                    load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE),
                    "<de.hh.up:gebietseinheit>BG09818</de.hh.up:gebietseinheit>",
                    "<de.hh.up:gebietseinheit> </de.hh.up:gebietseinheit>");

            assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
        }

        @Test
        void
                given_a_parser_for_another_namespace_when_parsing_hamburg_features_then_their_elements_are_skipped_and_it_fails() {
            WfsFeatureParser otherNamespace = new WfsFeatureParser("waermeplanung", "gebietseinheit", "geom", 25832);
            String xml = load(HamburgWfsFixtures.TARGET_WITH_HOLE);

            assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> otherNamespace.parse(xml));
        }

        @Test
        void given_truncated_xml_when_parsed_then_it_fails() {
            String complete = load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE);
            String truncated = complete.substring(0, complete.length() / 2);

            assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(truncated));
        }

        @Test
        void given_the_recorded_hits_response_when_parsed_then_there_are_no_features() {
            assertThat(parser.parse(load(HamburgWfsFixtures.HITS))).isEmpty();
        }

        @Test
        void given_schema_locations_pointing_to_a_server_when_parsed_then_the_server_is_not_contacted() {
            try (WfsStubServer schemaServer =
                    WfsStubServer.start(request -> WfsStubServer.StubResponse.ok("<xs:schema/>"))) {
                String schemaUrl = schemaServer.baseUrl().toString();
                String xml = load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE)
                        .replace("http://schemas.opengis.net/", schemaUrl + "/")
                        .replace("https://geodienste.hamburg.de/wfs_zielszenario_kwp", schemaUrl);

                List<WfsFeature> features = parser.parse(xml);

                assertThat(features).hasSize(8);
                assertThat(schemaServer.requests()).isEmpty();
            }
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE,
                    HamburgWfsFixtures.TARGET_MULTIPART,
                    HamburgWfsFixtures.TARGET_WITH_HOLE
                })
        void
                given_a_recorded_hamburg_response_as_a_stream_when_parsed_then_the_consumer_gets_the_same_features_in_order(
                        String fileName) {
            String xml = load(fileName);
            List<WfsFeature> fromString = parser.parse(xml);

            List<WfsFeature> fromStream = parseStreaming(parser, xml);

            assertThat(fromString).as("precondition: fixture has features").isNotEmpty();
            assertThat(fromStream).containsExactlyElementsOf(fromString);
            assertThat(fromStream)
                    .allSatisfy(feature -> assertThat(
                                    feature.geometry().orElseThrow().getSRID())
                            .isEqualTo(25832));
        }

        @Test
        void given_the_recorded_hamburg_response_as_a_stream_when_parsed_then_the_keys_arrive_in_document_order() {
            List<String> keys = new ArrayList<>();

            parser.parse(
                    streamOf(load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE)),
                    feature -> keys.add(feature.areaKey()));

            assertThat(keys).containsExactlyElementsOf(HamburgWfsFixtures.KEYS_IN_DOCUMENT_ORDER);
        }

        @Test
        void given_a_consumer_that_throws_when_parsing_a_stream_then_its_exception_propagates_and_parsing_stops() {
            IllegalStateException failure = new IllegalStateException("consumer failed");
            List<String> received = new ArrayList<>();
            InputStream xml = streamOf(load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE));

            assertThatThrownBy(() -> parser.parse(xml, feature -> {
                        received.add(feature.areaKey());
                        throw failure;
                    }))
                    .isSameAs(failure);
            assertThat(received).containsExactly(HamburgWfsFixtures.KEY_DECENTRALISED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"Service temporarily unavailable", "", "<wfs:FeatureCollection xmlns:wfs="})
        void given_a_stream_that_is_not_well_formed_xml_when_parsed_then_it_fails(String body) {
            assertThatExceptionOfType(HeatSupplySourceException.class)
                    .isThrownBy(() -> parser.parse(streamOf(body), feature -> {}));
        }

        @Test
        void given_a_truncated_stream_when_parsed_then_it_fails() {
            String complete = load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE);
            String truncated = complete.substring(0, complete.length() / 2);

            assertThatExceptionOfType(HeatSupplySourceException.class)
                    .isThrownBy(() -> parser.parse(streamOf(truncated), feature -> {}));
        }

        /** Replaces the srsName attribute of the gml:MultiSurface element; the inner polygon keeps its own. */
        private static String withMultiSurfaceSrs(String xml, String srsAttribute) {
            String replaced = xml.replaceFirst(MULTI_SURFACE_SRS, "$1" + srsAttribute);
            assertThat(replaced)
                    .as("precondition: srsName of gml:MultiSurface replaced")
                    .isNotEqualTo(xml);
            return replaced;
        }
    }

    /**
     * DS-BER-02 (#69): the generalised parser reads point geometries and is configured with another key attribute,
     * {@code adr_ident}, in namespace {@code adressen_rbs} and EPSG:25833.
     */
    @Nested
    class BerlinAddressConfiguration {

        private static final String POINT_SRS = "<gml:Point srsName=\"urn:ogc:def:crs:EPSG::25833\"";

        private final WfsFeatureParser parser = new WfsFeatureParser("adressen_rbs", "adr_ident", "geom", 25833);

        @Test
        void
                given_the_recorded_address_when_parsed_then_its_geometry_is_a_point_in_epsg_25833_with_the_exact_position() {
            WfsFeature feature = parser.parse(BerlinAddressWfsFixtures.load(BerlinAddressWfsFixtures.RATHAUSSTRASSE_15))
                    .getFirst();

            Geometry geometry = feature.geometry().orElseThrow();
            assertThat(geometry).isInstanceOf(Point.class);
            assertThat(geometry.getSRID()).isEqualTo(25833);
            assertThat(geometry.getCoordinate())
                    .isEqualTo(new Coordinate(
                            BerlinAddressWfsFixtures.RATHAUSSTRASSE_15_EASTING,
                            BerlinAddressWfsFixtures.RATHAUSSTRASSE_15_NORTHING));
        }

        @Test
        void given_the_key_attribute_adr_ident_when_parsed_then_it_is_the_key_and_not_part_of_the_values() {
            WfsFeature feature = parser.parse(BerlinAddressWfsFixtures.load(BerlinAddressWfsFixtures.RATHAUSSTRASSE_15))
                    .getFirst();

            assertThat(feature.areaKey()).isEqualTo(BerlinAddressWfsFixtures.KEY_RATHAUSSTRASSE_15);
            assertThat(feature.values())
                    .doesNotContainKeys("adr_ident", "geom")
                    .containsOnly(
                            Map.entry("strnam", "Rathausstraße"),
                            Map.entry("hausnr", "15"),
                            Map.entry("postleit", "10178"),
                            Map.entry("ot_name", "Mitte"),
                            Map.entry("bez_name", "Mitte"));
        }

        @Test
        void given_the_recorded_first_page_when_parsed_then_an_absent_suffix_is_absent_and_a_present_one_is_read() {
            List<WfsFeature> features =
                    parser.parse(BerlinAddressWfsFixtures.load(BerlinAddressWfsFixtures.FIRST_PAGE));

            assertThat(features)
                    .extracting(WfsFeature::areaKey, feature -> feature.value("hausnrz"))
                    .containsExactly(
                            tuple(BerlinAddressWfsFixtures.KEY_WERDERSTRASSE_20, Optional.empty()),
                            tuple(BerlinAddressWfsFixtures.KEY_WERDERSTRASSE_20A, Optional.of("A")));
            assertThat(features)
                    .allSatisfy(feature -> assertThat(feature.geometry())
                            .hasValueSatisfying(geometry -> assertThat(geometry).isInstanceOf(Point.class)));
        }

        @ParameterizedTest
        @ValueSource(strings = {"urn:ogc:def:crs:EPSG::4326", "EPSG:25832", "urn:ogc:def:crs:EPSG::3857"})
        void given_a_point_in_a_foreign_crs_when_parsed_then_it_fails(String srsName) {
            String xml = BerlinAddressWfsFixtures.replaceOnce(
                    BerlinAddressWfsFixtures.load(BerlinAddressWfsFixtures.RATHAUSSTRASSE_15),
                    POINT_SRS,
                    "<gml:Point srsName=\"" + srsName + "\"");

            assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
        }

        @Test
        void given_the_recorded_address_as_a_stream_when_parsed_then_the_consumer_gets_the_same_point_feature() {
            String xml = BerlinAddressWfsFixtures.load(BerlinAddressWfsFixtures.RATHAUSSTRASSE_15);

            assertThat(parseStreaming(parser, xml)).containsExactlyElementsOf(parser.parse(xml));
        }
    }

    /**
     * DS-HH-05 (#70): the geometry of {@code dog:Hauskoordinaten} is {@code iso19112:position}, i.e. in another
     * namespace than the attributes, and holds an XML comment before its {@code gml:Point} in EPSG:25832.
     */
    @Nested
    class HamburgAddressConfiguration {

        private static final String DOG = "http://www.adv-online.de/namespaces/adv/dog";
        private static final String ISO19112 = "http://www.opengis.net/iso19112";
        private static final QName POSITION = new QName(ISO19112, "position");
        private static final String POINT_SRS = "srsName=\"urn:ogc:def:crs:EPSG::25832\"";

        private final WfsFeatureParser parser = new WfsFeatureParser(DOG, "hausschluessel", POSITION, 25832);

        private static String rathausmarkt1() {
            return HamburgAddressWfsFixtures.featureCollection(
                    List.of(HamburgAddressWfsFixtures.member(HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_1)));
        }

        @Test
        void
                given_a_geometry_in_another_namespace_when_parsed_then_it_is_a_point_in_epsg_25832_with_the_exact_position() {
            WfsFeature feature = parser.parse(rathausmarkt1()).getFirst();

            Geometry geometry = feature.geometry().orElseThrow();
            assertThat(geometry).isInstanceOf(Point.class);
            assertThat(geometry.getSRID()).isEqualTo(25832);
            assertThat(geometry.getCoordinate())
                    .isEqualTo(new Coordinate(
                            HamburgAddressWfsFixtures.RATHAUSMARKT_1_EASTING,
                            HamburgAddressWfsFixtures.RATHAUSMARKT_1_NORTHING));
        }

        @Test
        void given_an_xml_comment_before_the_point_when_parsed_then_the_geometry_is_read() {
            String xml = rathausmarkt1();
            assertThat(xml).as("precondition: recorded comment in the position").contains("<!--Inlined geometry");

            assertThat(parser.parse(xml).getFirst().geometry()).isPresent();
        }

        @Test
        void
                given_the_recorded_address_when_parsed_then_key_and_dog_attributes_are_read_and_iso19112_elements_are_not() {
            WfsFeature feature = parser.parse(rathausmarkt1()).getFirst();

            assertThat(feature.areaKey()).isEqualTo(HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_1);
            assertThat(feature.values())
                    .containsOnly(
                            Map.entry("regierungsbezirk", "1"),
                            Map.entry("hausnummer", "1"),
                            Map.entry("strassenname", "Rathausmarkt"),
                            Map.entry("ortsteilname", "Hamburg-Altstadt,OT 0102"),
                            Map.entry("postleitzahl", "20095"));
        }

        @Test
        void given_an_element_position_in_the_source_namespace_when_parsed_then_it_is_a_value_and_not_the_geometry() {
            String member = HamburgAddressWfsFixtures.withoutElement(
                    HamburgAddressWfsFixtures.member(HamburgAddressWfsFixtures.KEY_RATHAUSMARKT_1),
                    "iso19112:position");
            member = HamburgAddressWfsFixtures.withExtraElement(
                    member, "<dog:position>565764.174 5933975.071</dog:position>");

            WfsFeature feature = parser.parse(HamburgAddressWfsFixtures.featureCollection(List.of(member)))
                    .getFirst();

            assertThat(feature.geometry()).isEmpty();
            assertThat(feature.value("position")).contains("565764.174 5933975.071");
        }

        @ParameterizedTest
        @ValueSource(strings = {"urn:ogc:def:crs:EPSG::25833", "EPSG:4326", "urn:ogc:def:crs:EPSG::3857"})
        void given_a_point_in_a_foreign_crs_when_parsed_then_it_fails(String srsName) {
            String xml = replaceOnce(rathausmarkt1(), POINT_SRS, "srsName=\"" + srsName + "\"");

            assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> parser.parse(xml));
        }

        @Test
        void given_the_recorded_addresses_as_a_stream_when_parsed_then_the_consumer_gets_the_same_features_in_order() {
            String xml = HamburgAddressWfsFixtures.load(HamburgAddressWfsFixtures.RATHAUSMARKT);

            List<WfsFeature> streamed = parseStreaming(parser, xml);

            assertThat(streamed).hasSize(13).containsExactlyElementsOf(parser.parse(xml));
            assertThat(streamed)
                    .allSatisfy(feature -> assertThat(feature.geometry()).isPresent());
        }

        @Test
        void
                given_the_string_constructor_when_parsing_berlin_addresses_then_it_equals_the_qname_constructor_in_the_source_namespace() {
            String xml = BerlinAddressWfsFixtures.load(BerlinAddressWfsFixtures.FIRST_PAGE);
            WfsFeatureParser byName = new WfsFeatureParser("adressen_rbs", "adr_ident", "geom", 25833);
            WfsFeatureParser byQName =
                    new WfsFeatureParser("adressen_rbs", "adr_ident", new QName("adressen_rbs", "geom"), 25833);

            List<WfsFeature> features = byName.parse(xml);

            assertThat(features)
                    .hasSize(2)
                    .allSatisfy(feature -> assertThat(feature.geometry()).isPresent());
            assertThat(byQName.parse(xml)).containsExactlyElementsOf(features);
        }

        @Test
        void
                given_a_parser_with_the_geometry_in_the_source_namespace_when_parsing_hamburg_then_the_position_is_skipped() {
            WfsFeatureParser sourceNamespaceGeometry = new WfsFeatureParser(DOG, "hausschluessel", "position", 25832);

            WfsFeature feature = sourceNamespaceGeometry.parse(rathausmarkt1()).getFirst();

            assertThat(feature.geometry()).isEmpty();
            assertThat(feature.values()).doesNotContainKey("position");
        }
    }
}
