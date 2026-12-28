package de.myheatplan.adapters.search.postgis;

import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.BERLIN_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.HAMBURG_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.WGS84_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.square;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;

import de.myheatplan.adapters.search.postgis.AddressFixtures.LocatedAddress;
import de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.Wgs84Point;
import de.myheatplan.adapters.search.postgis.VectorTiles.DecodedFeature;
import de.myheatplan.adapters.search.postgis.VectorTiles.DecodedLayer;
import de.myheatplan.adapters.search.postgis.VectorTiles.DecodedTile;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.adapters.shared.postgis.PostgisSchema;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import de.myheatplan.usecases.search.HeatSupplyTile;
import de.myheatplan.usecases.search.TileCoordinate;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Polygon;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * PostGIS integration test of the heat supply tiles (#75, ADR-0004, ADR-0005, ADR-0006). The tiles are decoded, so
 * the tests check layer, properties and geometries. Expected positions come from {@link TileGrid}, which computes the
 * XYZ grid without PostGIS. The version is opaque: only its format and when it changes are checked.
 */
@Testcontainers
class JdbcHeatSupplyTilesTest {

    private static final String BERLIN = "DS-BER-01";
    private static final String HAMBURG = "DS-HH-04";
    private static final String BERLIN_ADDRESSES = "DS-BER-02";
    private static final String KEY_1 = "0011000011000001";
    private static final String KEY_2 = "0011000011000002";
    private static final String KEY_3 = "0011000011000003";
    private static final String KEY_4 = "0011000011000004";

    /** A zoom 14 tile in central Berlin; areas are placed in it in tile units. */
    private static final TileGrid TILE = new TileGrid(14, 8802, 5373);

    private static final TileGrid EAST_NEIGHBOUR = new TileGrid(14, 8803, 5373);
    private static final double ONE_UNIT = 1.0;
    private static final String AREAS = "heat_supply_areas";
    private static final String LABELS = "heat_supply_area_labels";

    @Container
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    private static DataSource dataSource;
    private static HeatSupplyAreaFixtures fixtures;

    private JdbcHeatSupplyTiles tiles;

    @BeforeAll
    static void createSchema() {
        PostgisSchema.apply(POSTGIS);
        dataSource = new DriverManagerDataSource(POSTGIS.getJdbcUrl(), POSTGIS.getUsername(), POSTGIS.getPassword());
        fixtures = new HeatSupplyAreaFixtures(dataSource);
    }

    @BeforeEach
    void cleanTables() {
        fixtures.deleteAll();
        tiles = new JdbcHeatSupplyTiles(JdbcClient.create(dataSource));
    }

    // Criterion 1: areas with their properties

    @Test
    void given_a_Berlin_area_when_reading_its_tile_then_it_has_the_city_and_the_category_of_all_five_years() {
        HeatSupplyArea area = berlin(
                KEY_1,
                statement(StatementKind.STATUS_QUO, 2025, HeatSupplyCategory.DECENTRALISED),
                statement(StatementKind.BASE_YEAR, 2030, HeatSupplyCategory.HEAT_NETWORK_POSSIBLE),
                statement(StatementKind.BASE_YEAR, 2035, HeatSupplyCategory.HEAT_NETWORK_PLANNED),
                statement(StatementKind.BASE_YEAR, 2040, HeatSupplyCategory.HEAT_NETWORK_EXISTING),
                statement(StatementKind.BASE_YEAR, 2045, HeatSupplyCategory.NO_INFORMATION));
        insertInTile("ACTIVE", area);

        DecodedTile tile = read(TILE);

        assertThat(tile.layers())
                .filteredOn(layer -> layer.name().equals("heat_supply_areas"))
                .singleElement()
                .satisfies(layer -> assertThat(layer.extent()).isEqualTo(4096));
        assertThat(onlyFeature(tile).properties())
                .containsOnly(
                        entry("city", "BERLIN"),
                        entry("category_2025", "DECENTRALISED"),
                        entry("category_2030", "HEAT_NETWORK_POSSIBLE"),
                        entry("category_2035", "HEAT_NETWORK_PLANNED"),
                        entry("category_2040", "HEAT_NETWORK_EXISTING"),
                        entry("category_2045", "NO_INFORMATION"));
    }

    @Test
    void given_a_Hamburg_area_when_reading_its_tile_then_it_has_only_the_category_of_2040() {
        insert(
                HAMBURG,
                "ACTIVE",
                hamburg(statement(StatementKind.TARGET, 2040, HeatSupplyCategory.DECENTRALISED)),
                square(566000, 5934000, 200),
                HAMBURG_SRID);
        Wgs84Point inside = fixtures.toWgs84(566100, 5934100, HAMBURG_SRID);

        DecodedTile tile = read(TileGrid.containing(inside.longitude(), inside.latitude(), 12));

        assertThat(onlyFeature(tile).properties())
                .containsOnly(entry("city", "HAMBURG"), entry("category_2040", "DECENTRALISED"));
    }

    @Test
    void given_areas_of_both_sources_in_one_tile_when_reading_it_then_it_contains_both() {
        insertInTile("ACTIVE", berlin(KEY_1, HeatSupplyCategory.DECENTRALISED));
        insert(
                HAMBURG,
                "ACTIVE",
                hamburg(statement(StatementKind.TARGET, 2040, HeatSupplyCategory.DECENTRALISED)),
                TILE.rectangle(2500, 2500, 3500, 3500),
                WGS84_SRID);

        DecodedTile tile = read(TILE);

        assertThat(tile.layers()).hasSize(1);
        assertThat(tile.features())
                .extracting(feature -> feature.properties().get("city"))
                .containsExactlyInAnyOrder("BERLIN", "HAMBURG");
    }

    // Expected period (decision 2)

    @Test
    void given_a_period_with_both_bounds_when_reading_the_tile_then_both_years_are_integers() {
        insertInTile("ACTIVE", berlin(KEY_1, planned(StatementKind.BASE_YEAR, 2035, year(2030), year(2035))));

        assertThat(onlyFeature(read(TILE)).properties())
                .containsOnly(
                        entry("city", "BERLIN"),
                        entry("category_2035", "HEAT_NETWORK_PLANNED"),
                        entry("expected_from_2035", 2030L),
                        entry("expected_until_2035", 2035L));
    }

    /** Hamburg "from 2026" has no end. */
    @Test
    void given_a_period_with_only_a_start_when_reading_the_tile_then_the_end_is_absent() {
        insert(
                HAMBURG,
                "ACTIVE",
                hamburg(planned(StatementKind.TARGET, 2040, year(2026), Optional.empty())),
                TILE.rectangle(1000, 1000, 2000, 2000),
                WGS84_SRID);

        assertThat(onlyFeature(read(TILE)).properties())
                .containsOnly(
                        entry("city", "HAMBURG"),
                        entry("category_2040", "HEAT_NETWORK_PLANNED"),
                        entry("expected_from_2040", 2026L));
    }

    /** Berlin "until 2030" has no start; the bounds of two years are not mixed up. */
    @Test
    void given_periods_with_only_an_end_when_reading_the_tile_then_each_end_belongs_to_its_year() {
        insertInTile(
                "ACTIVE",
                berlin(
                        KEY_1,
                        planned(StatementKind.BASE_YEAR, 2030, Optional.empty(), year(2030)),
                        planned(StatementKind.BASE_YEAR, 2035, Optional.empty(), year(2034))));

        assertThat(onlyFeature(read(TILE)).properties())
                .containsOnly(
                        entry("city", "BERLIN"),
                        entry("category_2030", "HEAT_NETWORK_PLANNED"),
                        entry("expected_until_2030", 2030L),
                        entry("category_2035", "HEAT_NETWORK_PLANNED"),
                        entry("expected_until_2035", 2034L));
    }

    @Test
    void given_a_planned_network_without_a_period_when_reading_the_tile_then_both_bounds_are_absent() {
        insertInTile("ACTIVE", berlin(KEY_1, HeatSupplyCategory.HEAT_NETWORK_PLANNED));

        assertThat(onlyFeature(read(TILE)).properties().keySet())
                .contains("category_2035")
                .noneMatch(name -> name.startsWith("expected_"));
    }

    // Criterion 1: geometry

    /** Guards the transformation from the source CRS and the axis order; the position is computed without PostGIS. */
    @ParameterizedTest(name = "zoom {0}")
    @ValueSource(ints = {9, 14})
    void given_an_area_in_the_source_crs_when_reading_its_tile_then_it_lies_at_the_expected_place(int zoom) {
        double minX = 390200;
        double minY = 5819000;
        double side = 100;
        insert(
                BERLIN,
                "ACTIVE",
                berlin(KEY_1, HeatSupplyCategory.DECENTRALISED),
                square(minX, minY, side),
                BERLIN_SRID);
        Wgs84Point centre = fixtures.toWgs84(minX + side / 2, minY + side / 2, BERLIN_SRID);
        TileGrid grid = TileGrid.containing(centre.longitude(), centre.latitude(), zoom);
        List<Wgs84Point> corners = List.of(
                fixtures.toWgs84(minX, minY, BERLIN_SRID),
                fixtures.toWgs84(minX + side, minY, BERLIN_SRID),
                fixtures.toWgs84(minX + side, minY + side, BERLIN_SRID),
                fixtures.toWgs84(minX, minY + side, BERLIN_SRID));

        Geometry geometry = onlyFeature(read(grid)).geometry();

        assertEnvelope(
                geometry,
                corners.stream().mapToDouble(c -> grid.unitX(c.longitude())).toArray(),
                corners.stream().mapToDouble(c -> grid.unitY(c.latitude())).toArray());
    }

    @Test
    void given_an_area_with_a_hole_when_reading_its_tile_then_the_hole_is_kept() {
        String wkt = "POLYGON(" + TILE.ring(1000, 1000, 3000, 3000) + ", " + TILE.ring(1500, 1600, 2500, 2400) + ")";
        insert(BERLIN, "ACTIVE", berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), wkt, WGS84_SRID);

        Geometry geometry = onlyFeature(read(TILE)).geometry();

        assertThat(geometry.getNumGeometries()).isEqualTo(1);
        Polygon polygon = (Polygon) geometry.getGeometryN(0);
        assertEnvelope(polygon.getExteriorRing(), 1000, 1000, 3000, 3000);
        assertThat(polygon.getNumInteriorRing()).isEqualTo(1);
        assertEnvelope(polygon.getInteriorRingN(0), 1500, 1600, 2500, 2400);
    }

    @Test
    void given_an_area_with_two_parts_when_reading_its_tile_then_it_is_one_feature_with_both_parts() {
        String wkt =
                "MULTIPOLYGON((" + TILE.ring(500, 500, 1000, 1000) + "), (" + TILE.ring(2000, 2500, 3000, 3500) + "))";
        insert(BERLIN, "ACTIVE", berlin(KEY_1, HeatSupplyCategory.DECENTRALISED), wkt, WGS84_SRID);

        Geometry geometry = onlyFeature(read(TILE)).geometry();

        assertThat(geometry.getNumGeometries()).isEqualTo(2);
        List<Geometry> parts = IntStream.range(0, 2)
                .mapToObj(geometry::getGeometryN)
                .sorted((a, b) -> Double.compare(
                        a.getEnvelopeInternal().getMinX(),
                        b.getEnvelopeInternal().getMinX()))
                .toList();
        assertEnvelope(parts.get(0), 500, 500, 1000, 1000);
        assertEnvelope(parts.get(1), 2000, 2500, 3000, 3500);
    }

    // Tile edges and the 64 unit buffer

    /** The parts of the area are clipped at the buffer of 64 units around each tile. */
    @Test
    void given_an_area_across_a_tile_edge_when_reading_both_tiles_then_both_contain_their_part() {
        insert(
                BERLIN,
                "ACTIVE",
                berlin(KEY_1, HeatSupplyCategory.DECENTRALISED),
                TILE.rectangle(3000, 1000, 5000, 2000),
                WGS84_SRID);

        assertEnvelope(onlyFeature(read(TILE)).geometry(), 3000, 1000, 4096 + 64, 2000);
        assertEnvelope(onlyFeature(read(EAST_NEIGHBOUR)).geometry(), -64, 1000, 5000 - 4096, 2000);
    }

    @ParameterizedTest(name = "{0} {1} {2} {3}")
    @CsvSource({
        "-50, 1000, -10, 2000",
        "4106, 1000, 4146, 2000",
        "1000, -50, 2000, -10",
        "1000, 4106, 2000, 4146",
    })
    void given_an_area_only_in_the_buffer_when_reading_the_tile_then_it_is_contained(
            double minX, double minY, double maxX, double maxY) {
        insert(
                BERLIN,
                "ACTIVE",
                berlin(KEY_1, HeatSupplyCategory.DECENTRALISED),
                TILE.rectangle(minX, minY, maxX, maxY),
                WGS84_SRID);

        assertEnvelope(onlyFeature(read(TILE)).geometry(), minX, minY, maxX, maxY);
    }

    @ParameterizedTest(name = "{0} {1} {2} {3}")
    @CsvSource({
        "-200, 1000, -70, 2000",
        "4166, 1000, 4300, 2000",
        "1000, -200, 2000, -70",
        "1000, 4166, 2000, 4300",
    })
    void given_an_area_beyond_the_buffer_when_reading_the_tile_then_it_is_not_contained(
            double minX, double minY, double maxX, double maxY) {
        insert(
                BERLIN,
                "ACTIVE",
                berlin(KEY_1, HeatSupplyCategory.DECENTRALISED),
                TILE.rectangle(minX, minY, maxX, maxY),
                WGS84_SRID);

        assertThat(read(TILE).features()).isEmpty();
    }

    // Criterion 2: empty tiles

    @Test
    void given_areas_in_Berlin_when_reading_a_tile_in_Munich_then_it_is_empty_and_has_the_current_version() {
        insertInTile("ACTIVE", berlin(KEY_1, HeatSupplyCategory.DECENTRALISED));

        HeatSupplyTile tile = tiles.tileAt(coordinate(TileGrid.containing(11.5755, 48.1374, 12)));

        assertThat(tile.content()).isEmpty();
        assertThat(tile.version()).isEqualTo(tiles.currentVersion());
    }

    @Test
    void given_an_empty_database_when_reading_a_tile_then_it_is_empty_and_has_a_version() {
        HeatSupplyTile tile = tiles.tileAt(coordinate(TILE));

        assertThat(tile.content()).isEmpty();
        assertVersion(tile.version());
        assertThat(tiles.currentVersion()).isEqualTo(tile.version());
    }

    // Only active versions

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"IMPORTING", "SUPERSEDED", "FAILED"})
    void given_only_a_version_that_is_not_active_when_reading_its_tile_then_it_is_empty(String status) {
        insertInTile(status, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED));

        assertThat(tiles.tileAt(coordinate(TILE)).content()).isEmpty();
    }

    @Test
    void given_versions_of_every_status_when_reading_the_tile_then_only_the_active_area_is_delivered() {
        insertInTile("IMPORTING", berlin(KEY_1, HeatSupplyCategory.NO_INFORMATION));
        insertInTile("SUPERSEDED", berlin(KEY_2, HeatSupplyCategory.NO_RELEVANT_HEAT_DEMAND));
        insertInTile("FAILED", berlin(KEY_3, HeatSupplyCategory.UNKNOWN));
        insertInTile("ACTIVE", berlin(KEY_4, HeatSupplyCategory.DECENTRALISED));

        assertThat(onlyFeature(read(TILE)).properties()).containsEntry("category_2045", "DECENTRALISED");
    }

    // One label per planned area (#77)

    /**
     * The expected label positions are the middle of the rectangles: in the buffer of {@link #TILE}, on the corner of
     * four tiles and, for an area with two parts, in the larger part.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("areasInSeveralTiles")
    void given_a_planned_area_in_several_tiles_when_reading_them_then_exactly_one_label_exists_in_total(
            String position, String wkt) {
        insert(BERLIN, "ACTIVE", berlin(KEY_1, HeatSupplyCategory.HEAT_NETWORK_PLANNED), wkt, WGS84_SRID);

        List<DecodedTile> neighbours = readWithNeighbours(TILE);

        assertThat(neighbours)
                .filteredOn(tile -> !tile.featuresOf(AREAS).isEmpty())
                .as("tiles with a part of the area")
                .hasSizeGreaterThan(1);
        assertThat(neighbours.stream().flatMap(tile -> tile.featuresOf(LABELS).stream()))
                .as("labels in all tiles")
                .hasSize(1);
    }

    private static Stream<Arguments> areasInSeveralTiles() {
        return Stream.of(
                Arguments.of("middle just beyond the edge", TILE.rectangle(3000, 1000, 5232, 2000)),
                Arguments.of("middle on the corner of four tiles", TILE.rectangle(3096, 3096, 5096, 5096)),
                Arguments.of(
                        "two parts in different tiles",
                        "MULTIPOLYGON((" + TILE.ring(500, 500, 1000, 1000) + "), (" + TILE.ring(5000, 1000, 7000, 3000)
                                + "))"));
    }

    /** The meridian of Greenwich is a tile edge that EPSG:4326 and Web Mercator both represent exactly. */
    @Test
    void given_a_label_point_exactly_on_a_tile_edge_when_reading_both_tiles_then_only_one_has_the_label() {
        TileGrid west = new TileGrid(14, 8191, 5373);
        TileGrid east = new TileGrid(14, 8192, 5373);
        insert(
                BERLIN,
                "ACTIVE",
                berlin(KEY_1, HeatSupplyCategory.HEAT_NETWORK_PLANNED),
                west.rectangle(3096, 1000, 5096, 2000),
                WGS84_SRID);

        assertThat(Stream.of(west, east).flatMap(grid -> read(grid).featuresOf(LABELS).stream()))
                .hasSize(1);
    }

    /** The centroid of this area lies in its hole. */
    @Test
    void given_a_planned_area_with_a_hole_when_reading_its_tile_then_the_label_is_a_point_inside_the_area() {
        String wkt = "POLYGON(" + TILE.ring(1000, 1000, 3000, 3000) + ", " + TILE.ring(1200, 1200, 2800, 2800) + ")";
        insert(BERLIN, "ACTIVE", berlin(KEY_1, HeatSupplyCategory.HEAT_NETWORK_PLANNED), wkt, WGS84_SRID);

        DecodedTile tile = read(TILE);

        Geometry label = onlyLabel(tile).geometry();
        assertThat(label.getCoordinates()).hasSize(1);
        assertThat(onlyFeature(tile).geometry().contains(label))
                .as("%s inside the area", label)
                .isTrue();
    }

    @Test
    void given_a_planned_area_when_reading_tiles_below_zoom_14_then_they_have_the_area_but_no_label() {
        insertInTile("ACTIVE", berlin(KEY_1, HeatSupplyCategory.HEAT_NETWORK_PLANNED));

        assertThat(read(TILE).featuresOf(LABELS)).as("labels at zoom 14").hasSize(1);
        for (int zoom = 9; zoom < 14; zoom++) {
            int scale = 1 << (14 - zoom);
            DecodedTile tile = read(new TileGrid(zoom, TILE.x() / scale, TILE.y() / scale));
            assertThat(tile.layers())
                    .as("layers at zoom %d", zoom)
                    .extracting(DecodedLayer::name)
                    .containsExactly(AREAS);
        }
    }

    /** One planned year is enough; all other categories have no period to show. */
    @Test
    void given_planned_and_other_areas_when_reading_their_tile_then_only_the_planned_area_has_a_label() {
        long versionId = fixtures.insertVersion(BERLIN, "ACTIVE");
        HeatSupplyArea planned = berlin(
                KEY_1,
                statement(StatementKind.BASE_YEAR, 2030, HeatSupplyCategory.DECENTRALISED),
                statement(StatementKind.BASE_YEAR, 2045, HeatSupplyCategory.HEAT_NETWORK_PLANNED));
        fixtures.insertArea(versionId, planned, TILE.rectangle(100, 100, 300, 300), WGS84_SRID);
        List<HeatSupplyCategory> others = Stream.of(HeatSupplyCategory.values())
                .filter(category -> category != HeatSupplyCategory.HEAT_NETWORK_PLANNED)
                .toList();
        for (int index = 0; index < others.size(); index++) {
            int minX = 400 * (index + 1) + 100;
            fixtures.insertArea(
                    versionId,
                    berlin("%016d".formatted(index), others.get(index)),
                    TILE.rectangle(minX, 100, minX + 200, 300),
                    WGS84_SRID);
        }

        DecodedTile tile = read(TILE);

        assertThat(tile.featuresOf(AREAS)).hasSize(others.size() + 1);
        assertThat(onlyLabel(tile).properties()).containsEntry("category_2045", "HEAT_NETWORK_PLANNED");
    }

    @Test
    void given_a_planned_area_when_reading_its_tile_then_the_label_has_the_properties_of_each_year_like_the_area() {
        insertInTile(
                "ACTIVE",
                berlin(
                        KEY_1,
                        statement(StatementKind.STATUS_QUO, 2025, HeatSupplyCategory.DECENTRALISED),
                        planned(StatementKind.BASE_YEAR, 2030, Optional.empty(), year(2030)),
                        planned(StatementKind.BASE_YEAR, 2035, year(2031), year(2035))));

        DecodedTile tile = read(TILE);

        assertThat(tile.layers())
                .extracting(DecodedLayer::name, DecodedLayer::extent)
                .containsExactlyInAnyOrder(tuple(AREAS, 4096), tuple(LABELS, 4096));
        assertThat(onlyLabel(tile).properties())
                .containsOnly(
                        entry("city", "BERLIN"),
                        entry("category_2025", "DECENTRALISED"),
                        entry("category_2030", "HEAT_NETWORK_PLANNED"),
                        entry("expected_until_2030", 2030L),
                        entry("category_2035", "HEAT_NETWORK_PLANNED"),
                        entry("expected_from_2035", 2031L),
                        entry("expected_until_2035", 2035L))
                .isEqualTo(onlyFeature(tile).properties());
    }

    @Test
    void given_planned_areas_in_versions_of_every_status_when_reading_the_tile_then_only_the_active_one_has_a_label() {
        insertInTile("IMPORTING", berlin(KEY_1, planned(StatementKind.BASE_YEAR, 2035, Optional.empty(), year(2031))));
        insertInTile("SUPERSEDED", berlin(KEY_2, planned(StatementKind.BASE_YEAR, 2035, Optional.empty(), year(2032))));
        insertInTile("FAILED", berlin(KEY_3, planned(StatementKind.BASE_YEAR, 2035, Optional.empty(), year(2033))));
        insertInTile("ACTIVE", berlin(KEY_4, planned(StatementKind.BASE_YEAR, 2035, Optional.empty(), year(2034))));

        assertThat(onlyLabel(read(TILE)).properties()).containsEntry("expected_until_2035", 2034L);
    }

    // Criterion 3: version

    /**
     * Browsers keep tiles for a year, so tiles with labels need another version than the tiles without them had for the
     * same data. For an empty database that was the start of the MD5 hash of the format number 1.
     */
    @Test
    void given_the_same_data_when_the_tiles_have_labels_then_the_version_differs_from_the_tiles_without_them() {
        assertThat(tiles.currentVersion()).isNotEqualTo("c4ca4238a0b9");
    }

    /** Also a new import with unchanged areas gives a new version. */
    @ParameterizedTest(name = "{0}")
    @EnumSource(City.class)
    void given_active_data_of_both_cities_when_a_new_version_of_one_becomes_active_then_the_version_changes(City city) {
        long berlinVersion = insertBerlin("ACTIVE");
        long hamburgVersion = insertHamburg("ACTIVE");
        String before = tiles.currentVersion();

        long newVersion = city == City.BERLIN ? insertBerlin("IMPORTING") : insertHamburg("IMPORTING");
        String whileImporting = tiles.currentVersion();
        fixtures.setStatus(city == City.BERLIN ? berlinVersion : hamburgVersion, "SUPERSEDED");
        fixtures.setStatus(newVersion, "ACTIVE");

        assertVersion(before);
        assertThat(whileImporting).as("version while the import runs").isEqualTo(before);
        assertVersion(tiles.currentVersion());
        assertThat(tiles.currentVersion()).isNotEqualTo(before);
        assertThat(tiles.tileAt(coordinate(TILE)).version()).isEqualTo(tiles.currentVersion());
    }

    @Test
    void given_unchanged_data_when_reading_the_version_twice_then_it_stays_the_same() {
        insertBerlin("ACTIVE");
        insertHamburg("ACTIVE");

        assertThat(tiles.currentVersion()).isEqualTo(tiles.currentVersion());
    }

    @Test
    void given_active_areas_when_an_address_import_becomes_active_then_the_version_stays_the_same() {
        insertBerlin("ACTIVE");
        String before = tiles.currentVersion();

        new AddressFixtures(dataSource)
                .insertVersionWith(
                        BERLIN_ADDRESSES,
                        "ACTIVE",
                        List.of(new LocatedAddress(
                                new Address(
                                        City.BERLIN,
                                        "0000999001",
                                        "Rathausstraße",
                                        15,
                                        Optional.empty(),
                                        "10178",
                                        "Mitte",
                                        "Mitte"),
                                13.4088,
                                52.5186)));

        assertThat(tiles.currentVersion()).isEqualTo(before);
    }

    @Test
    void given_active_areas_when_an_import_fails_then_the_version_stays_the_same() {
        insertBerlin("ACTIVE");
        String before = tiles.currentVersion();

        long failed = insertBerlin("IMPORTING");
        fixtures.setStatus(failed, "FAILED");

        assertThat(tiles.currentVersion()).isEqualTo(before);
    }

    @Test
    void given_active_areas_when_reading_a_tile_then_its_version_is_the_current_version() {
        insertBerlin("ACTIVE");
        insertHamburg("ACTIVE");

        HeatSupplyTile tile = tiles.tileAt(coordinate(TILE));

        assertVersion(tile.version());
        assertThat(tile.version()).isEqualTo(tiles.currentVersion());
    }

    private DecodedTile read(TileGrid grid) {
        return VectorTiles.decode(tiles.tileAt(coordinate(grid)).content());
    }

    private static TileCoordinate coordinate(TileGrid grid) {
        return new TileCoordinate(grid.zoom(), grid.x(), grid.y());
    }

    /** The tile and the eight tiles around it. */
    private List<DecodedTile> readWithNeighbours(TileGrid grid) {
        return IntStream.rangeClosed(-1, 1)
                .boxed()
                .flatMap(dx -> IntStream.rangeClosed(-1, 1)
                        .mapToObj(dy -> read(new TileGrid(grid.zoom(), grid.x() + dx, grid.y() + dy))))
                .toList();
    }

    /** The only area of the tile, without its label. */
    private static DecodedFeature onlyFeature(DecodedTile tile) {
        return onlyFeatureOf(tile, AREAS);
    }

    private static DecodedFeature onlyLabel(DecodedTile tile) {
        return onlyFeatureOf(tile, LABELS);
    }

    private static DecodedFeature onlyFeatureOf(DecodedTile tile, String layerName) {
        List<DecodedFeature> features = tile.featuresOf(layerName);
        assertThat(features).as("features of the layer %s", layerName).hasSize(1);
        return features.getFirst();
    }

    private long insertBerlin(String status) {
        return insertInTile(status, berlin(KEY_1, HeatSupplyCategory.DECENTRALISED));
    }

    private long insertHamburg(String status) {
        return insert(
                HAMBURG,
                status,
                hamburg(statement(StatementKind.TARGET, 2040, HeatSupplyCategory.DECENTRALISED)),
                square(566000, 5934000, 200),
                HAMBURG_SRID);
    }

    /** Inserts the Berlin area as a rectangle inside {@link #TILE} into a new data version. */
    private long insertInTile(String status, HeatSupplyArea area) {
        return insert(BERLIN, status, area, TILE.rectangle(1000, 1000, 2000, 2000), WGS84_SRID);
    }

    private long insert(String sourceId, String status, HeatSupplyArea area, String wkt, int srid) {
        long versionId = fixtures.insertVersion(sourceId, status);
        fixtures.insertArea(versionId, area, wkt, srid);
        return versionId;
    }

    private static void assertVersion(String version) {
        assertThat(version).matches("[0-9a-f]{12}");
    }

    private static void assertEnvelope(Geometry actual, double minX, double minY, double maxX, double maxY) {
        assertEnvelope(actual, new double[] {minX, maxX}, new double[] {minY, maxY});
    }

    private static void assertEnvelope(Geometry actual, double[] expectedX, double[] expectedY) {
        Envelope envelope = actual.getEnvelopeInternal();
        assertThat(envelope.getMinX()).as("west").isCloseTo(min(expectedX), within(ONE_UNIT));
        assertThat(envelope.getMaxX()).as("east").isCloseTo(max(expectedX), within(ONE_UNIT));
        assertThat(envelope.getMinY()).as("north").isCloseTo(min(expectedY), within(ONE_UNIT));
        assertThat(envelope.getMaxY()).as("south").isCloseTo(max(expectedY), within(ONE_UNIT));
    }

    private static double min(double... values) {
        return DoubleStream.of(values).min().orElseThrow();
    }

    private static double max(double... values) {
        return DoubleStream.of(values).max().orElseThrow();
    }

    /** Berlin area with the same category in all five years. */
    private static HeatSupplyArea berlin(String areaKey, HeatSupplyCategory category) {
        return berlin(
                areaKey,
                statement(StatementKind.STATUS_QUO, 2025, category),
                statement(StatementKind.BASE_YEAR, 2030, category),
                statement(StatementKind.BASE_YEAR, 2035, category),
                statement(StatementKind.BASE_YEAR, 2040, category),
                statement(StatementKind.BASE_YEAR, 2045, category));
    }

    private static HeatSupplyArea berlin(String areaKey, SupplyStatement... outlook) {
        return new HeatSupplyArea(City.BERLIN, new SourceReference(BERLIN, areaKey), List.of(outlook));
    }

    private static HeatSupplyArea hamburg(SupplyStatement target) {
        return new HeatSupplyArea(City.HAMBURG, new SourceReference(HAMBURG, "4711"), List.of(target));
    }

    private static SupplyStatement statement(StatementKind kind, int year, HeatSupplyCategory category) {
        return new SupplyStatement(kind, Year.of(year), category, Optional.empty(), Optional.empty(), Optional.empty());
    }

    private static SupplyStatement planned(StatementKind kind, int year, Optional<Year> from, Optional<Year> until) {
        return new SupplyStatement(
                kind,
                Year.of(year),
                HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                Optional.empty(),
                Optional.of(new ExpectedPeriod(from, until)),
                Optional.empty());
    }

    private static Optional<Year> year(int year) {
        return Optional.of(Year.of(year));
    }
}
