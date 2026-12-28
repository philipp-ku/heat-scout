package de.myheatplan.adapters.importing.wfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckArea;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpType;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedBuildingCheckArea;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/** Collects the areas and anomalies of one building check layer, shared by the Hamburg and Berlin sources (#103). */
class BuildingCheckLayerCollectorTest {

    private static final String LAYER = "test_layer";
    private static final String SOURCE_ID = "DS-TEST-01";
    private static final int SRID = 25833;
    private static final String VALUE = "share";
    private static final String UNUSABLE = "unusable";

    private static final GeometryFactory FACTORY = new GeometryFactory();
    private static final MultiPolygon SQUARE = multiPolygon(at(0, 0), at(0, 10), at(10, 10), at(10, 0), at(0, 0));
    private static final MultiPolygon BOW_TIE = multiPolygon(at(0, 0), at(10, 10), at(10, 0), at(0, 10), at(0, 0));
    private static final String SELF_INTERSECTION = "Self-intersection";

    private final BuildingCheckLayerCollector collector =
            new BuildingCheckLayerCollector(LAYER, City.BERLIN, SOURCE_ID, SRID, BuildingCheckLayerCollectorTest::read);

    // --- areas ---

    @Test
    void given_a_feature_when_added_then_it_becomes_an_area_with_city_source_fact_and_geometry() throws ParseException {
        collector.add(feature("1001", "57", SQUARE));

        assertThat(collector.areas()).hasSize(1);
        ImportedBuildingCheckArea imported = collector.areas().getFirst();
        assertThat(imported.area())
                .isEqualTo(new BuildingCheckArea(
                        City.BERLIN, new SourceReference(SOURCE_ID, "1001"), fact(OptionalInt.of(57))));
        assertThat(imported.geometry().srid()).isEqualTo(SRID);
        assertThat(decoded(imported).equalsExact(SQUARE)).isTrue();
        assertThat(collector.anomalies()).isEmpty();
    }

    @Test
    void given_another_city_and_srid_when_a_feature_is_added_then_the_area_carries_them() {
        BuildingCheckLayerCollector hamburg = new BuildingCheckLayerCollector(
                LAYER, City.HAMBURG, SOURCE_ID, 25832, BuildingCheckLayerCollectorTest::read);

        hamburg.add(feature("1001", "57", SQUARE));

        assertThat(hamburg.areas()).singleElement().satisfies(imported -> {
            assertThat(imported.area().city()).isEqualTo(City.HAMBURG);
            assertThat(imported.geometry().srid()).isEqualTo(25832);
        });
    }

    @Test
    void given_unsorted_features_when_added_then_areas_are_sorted_by_key_and_counted() {
        collector.add(feature("1003", "3", SQUARE));
        collector.add(feature("1001", "1", SQUARE));
        collector.add(feature("1002", "2", SQUARE));

        assertThat(collector.areas())
                .extracting(imported -> imported.area().sourceRef().areaKey())
                .containsExactly("1001", "1002", "1003");
        assertThat(collector.areaKeys()).containsExactlyInAnyOrder("1001", "1002", "1003");
        assertThat(collector.count()).isEqualTo(3);
    }

    @Test
    void given_no_feature_when_asked_then_everything_is_empty() {
        assertThat(collector.count()).isZero();
        assertThat(collector.areaKeys()).isEmpty();
        assertThat(collector.areas()).isEmpty();
        assertThat(collector.anomalies()).isEmpty();
    }

    // --- anomalies ---

    @Test
    void given_an_unusable_value_when_added_then_the_area_is_kept_and_the_anomaly_reported() {
        collector.add(feature("1001", UNUSABLE, SQUARE));

        assertThat(collector.areas())
                .singleElement()
                .satisfies(imported -> assertThat(imported.area().fact()).isEqualTo(fact(OptionalInt.empty())));
        assertThat(collector.anomalies()).containsExactly(new SourceAnomaly("1001", VALUE, UNUSABLE));
    }

    @Test
    void given_an_invalid_geometry_when_added_then_it_is_passed_on_unchanged_and_reported() throws ParseException {
        collector.add(feature("1001", "57", BOW_TIE));

        assertThat(decoded(collector.areas().getFirst()).equalsExact(BOW_TIE)).isTrue();
        assertThat(collector.anomalies())
                .containsExactly(new SourceAnomaly("1001", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION));
    }

    @Test
    void given_several_anomalies_when_added_unsorted_then_they_are_sorted_by_key_and_value_comes_before_geometry() {
        collector.add(feature("1003", UNUSABLE, SQUARE));
        collector.add(feature("1002", UNUSABLE, BOW_TIE));
        collector.add(feature("1001", "1", BOW_TIE));

        assertThat(collector.anomalies())
                .containsExactly(
                        new SourceAnomaly("1001", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION),
                        new SourceAnomaly("1002", VALUE, UNUSABLE),
                        new SourceAnomaly("1002", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION),
                        new SourceAnomaly("1003", VALUE, UNUSABLE));
    }

    /** #146: a solar building can have several unusable attributes. */
    @Test
    void given_a_reading_with_several_anomalies_when_added_then_all_are_reported_in_order_before_the_geometry() {
        SourceAnomaly modules = new SourceAnomaly("1001", "modules", "-1");
        SourceAnomaly power = new SourceAnomaly("1001", "power", "-0.4");
        BuildingCheckLayerCollector severalAnomalies = new BuildingCheckLayerCollector(
                LAYER,
                City.BERLIN,
                SOURCE_ID,
                SRID,
                feature -> new FactReading(fact(OptionalInt.empty()), List.of(modules, power)));

        severalAnomalies.add(feature("1001", "57", BOW_TIE));

        assertThat(severalAnomalies.anomalies())
                .containsExactly(
                        modules, power, new SourceAnomaly("1001", SourceAnomaly.GEOMETRY_FIELD, SELF_INTERSECTION));
    }

    @Test
    void given_a_fact_reading_when_asked_for_its_anomalies_then_they_are_those_it_was_created_with() {
        SourceAnomaly anomaly = new SourceAnomaly("1001", VALUE, UNUSABLE);

        assertThat(new FactReading(fact(OptionalInt.of(57)), Optional.empty()).anomalies())
                .isEmpty();
        assertThat(new FactReading(fact(OptionalInt.empty()), Optional.of(anomaly)).anomalies())
                .containsExactly(anomaly);
        assertThat(new FactReading(fact(OptionalInt.empty()), List.of(anomaly, anomaly)).anomalies())
                .containsExactly(anomaly, anomaly);
    }

    // --- failures ---

    @Test
    void given_a_duplicate_key_when_added_then_it_fails_and_names_the_key_and_the_layer() {
        collector.add(feature("1001", "57", SQUARE));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> collector.add(feature("1001", "57", SQUARE)))
                .withMessageContaining("1001")
                .withMessageContaining(LAYER);
    }

    @Test
    void given_a_feature_without_geometry_when_added_then_it_fails_and_names_the_area() {
        WfsFeature withoutGeometry = new WfsFeature("1001", Map.of(VALUE, "57"), Optional.empty());

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> collector.add(withoutGeometry))
                .withMessageContaining("1001");
    }

    @Test
    void given_no_feature_when_required_not_empty_then_it_fails_and_names_the_layer() {
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(collector::requireNotEmpty)
                .withMessage("layer " + LAYER + " is empty");
    }

    @Test
    void given_one_feature_when_required_not_empty_then_it_passes() {
        collector.add(feature("1001", "57", SQUARE));

        assertThatCode(collector::requireNotEmpty).doesNotThrowAnyException();
    }

    // --- null checks ---

    @Test
    void given_a_null_layer_name_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BuildingCheckLayerCollector(
                        null, City.BERLIN, SOURCE_ID, SRID, BuildingCheckLayerCollectorTest::read));
    }

    @Test
    void given_a_null_city_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BuildingCheckLayerCollector(
                        LAYER, null, SOURCE_ID, SRID, BuildingCheckLayerCollectorTest::read));
    }

    @Test
    void given_a_null_source_id_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new BuildingCheckLayerCollector(
                        LAYER, City.BERLIN, null, SRID, BuildingCheckLayerCollectorTest::read));
    }

    @Test
    void given_a_null_fact_reader_when_created_then_it_fails() {
        Function<WfsFeature, FactReading> none = null;

        assertThatNullPointerException()
                .isThrownBy(() -> new BuildingCheckLayerCollector(LAYER, City.BERLIN, SOURCE_ID, SRID, none));
    }

    @Test
    void given_a_fact_reading_with_a_null_fact_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new FactReading(null, Optional.empty()));
    }

    @Test
    void given_a_fact_reading_with_a_null_anomaly_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new FactReading(fact(OptionalInt.empty()), (Optional<SourceAnomaly>) null));
    }

    @Test
    void given_a_fact_reading_with_a_null_list_of_anomalies_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new FactReading(fact(OptionalInt.empty()), (List<SourceAnomaly>) null));
    }

    // --- test data ---

    /** Fact reader of the test: the share, or missing with an anomaly for the value {@link #UNUSABLE}. */
    private static FactReading read(WfsFeature feature) {
        String value = feature.value(VALUE).orElseThrow();
        return UNUSABLE.equals(value)
                ? new FactReading(
                        fact(OptionalInt.empty()), Optional.of(new SourceAnomaly(feature.areaKey(), VALUE, value)))
                : new FactReading(fact(OptionalInt.of(Integer.parseInt(value))), Optional.empty());
    }

    private static BuildingCheckFact fact(OptionalInt share) {
        return new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, share);
    }

    private static WfsFeature feature(String areaKey, String value, Geometry geometry) {
        return new WfsFeature(areaKey, Map.of(VALUE, value), Optional.of(geometry));
    }

    private static Geometry decoded(ImportedBuildingCheckArea imported) throws ParseException {
        return new WKBReader().read(imported.geometry().wkb());
    }

    private static MultiPolygon multiPolygon(Coordinate... ring) {
        return FACTORY.createMultiPolygon(new Polygon[] {FACTORY.createPolygon(ring)});
    }

    private static Coordinate at(double x, double y) {
        return new Coordinate(x, y);
    }
}
