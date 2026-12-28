package de.myheatplan.adapters.importing.wfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/** Geometry of an area feature as stored by the imports, with the check of its validity (#102). */
class WfsAreaGeometryTest {

    private static final String AREA_KEY = "1001";
    private static final int SRID = 25832;
    private static final GeometryFactory FACTORY = new GeometryFactory();

    @Test
    void given_a_multi_polygon_when_created_then_its_geometry_is_2d_wkb_in_the_given_srid() throws ParseException {
        MultiPolygon square = multiPolygon(at(0, 0), at(0, 10), at(10, 10), at(10, 0), at(0, 0));

        WfsAreaGeometry geometry = WfsAreaGeometry.of(feature(square), SRID);

        Geometry decoded = new WKBReader().read(geometry.areaGeometry().wkb());
        assertThat(geometry.areaGeometry().srid()).isEqualTo(SRID);
        assertThat(decoded).isInstanceOf(MultiPolygon.class);
        assertThat(decoded.equalsExact(square)).isTrue();
        assertThat(decoded.getCoordinate().getZ()).isNaN();
    }

    @Test
    void given_another_srid_when_created_then_the_geometry_has_this_srid() {
        MultiPolygon square = multiPolygon(at(0, 0), at(0, 10), at(10, 10), at(10, 0), at(0, 0));

        assertThat(WfsAreaGeometry.of(feature(square), 25833).areaGeometry().srid())
                .isEqualTo(25833);
    }

    @Test
    void given_a_valid_geometry_when_created_then_there_is_no_anomaly() {
        MultiPolygon square = multiPolygon(at(0, 0), at(0, 10), at(10, 10), at(10, 0), at(0, 0));

        assertThat(WfsAreaGeometry.of(feature(square), SRID).anomaly()).isEmpty();
    }

    @Test
    void given_an_invalid_geometry_when_created_then_it_is_passed_on_unchanged_and_reported_as_anomaly()
            throws ParseException {
        MultiPolygon bowTie = multiPolygon(at(0, 0), at(10, 10), at(10, 0), at(0, 10), at(0, 0));

        WfsAreaGeometry geometry = WfsAreaGeometry.of(feature(bowTie), SRID);

        assertThat(geometry.anomaly())
                .contains(new SourceAnomaly(AREA_KEY, SourceAnomaly.GEOMETRY_FIELD, "Self-intersection"));
        assertThat(new WKBReader().read(geometry.areaGeometry().wkb()).equalsExact(bowTie))
                .isTrue();
    }

    @Test
    void given_a_feature_without_geometry_when_created_then_it_fails_and_names_the_area() {
        WfsFeature feature = new WfsFeature(AREA_KEY, Map.of(), Optional.empty());

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> WfsAreaGeometry.of(feature, SRID))
                .withMessage("area 1001 has no polygon geometry");
    }

    @Test
    void given_a_point_geometry_when_created_then_it_fails_and_names_the_area() {
        WfsFeature feature = feature(FACTORY.createPoint(at(1, 2)));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> WfsAreaGeometry.of(feature, SRID))
                .withMessage("area 1001 has no polygon geometry");
    }

    private static WfsFeature feature(Geometry geometry) {
        return new WfsFeature(AREA_KEY, Map.of(), Optional.of(geometry));
    }

    private static MultiPolygon multiPolygon(Coordinate... ring) {
        return FACTORY.createMultiPolygon(new Polygon[] {FACTORY.createPolygon(ring)});
    }

    /** A coordinate with a height, which must not reach the WKB. */
    private static Coordinate at(double x, double y) {
        return new Coordinate(x, y, 5);
    }
}
