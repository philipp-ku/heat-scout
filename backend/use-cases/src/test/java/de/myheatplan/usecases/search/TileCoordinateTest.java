package de.myheatplan.usecases.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Coordinate of a heat supply tile (#75, decision 3): zoom 9 to 14, x and y inside the grid of the zoom level. */
class TileCoordinateTest {

    @Test
    void given_the_zoom_range_when_reading_the_constants_then_it_is_9_to_14() {
        assertThat(TileCoordinate.MIN_ZOOM).isEqualTo(9);
        assertThat(TileCoordinate.MAX_ZOOM).isEqualTo(14);
    }

    /** The grid has 2^zoom tiles per side: 512 at zoom 9 and 16384 at zoom 14. */
    @ParameterizedTest(name = "{0}/{1}/{2}")
    @CsvSource({
        "9, 0, 0",
        "9, 511, 0",
        "9, 0, 511",
        "9, 511, 511",
        "14, 0, 0",
        "14, 16383, 0",
        "14, 0, 16383",
        "14, 16383, 16383"
    })
    void given_a_zoom_and_position_at_the_limits_when_created_then_it_is_accepted(int zoom, int x, int y) {
        TileCoordinate coordinate = new TileCoordinate(zoom, x, y);

        assertThat(coordinate.zoom()).isEqualTo(zoom);
        assertThat(coordinate.x()).isEqualTo(x);
        assertThat(coordinate.y()).isEqualTo(y);
    }

    @ParameterizedTest(name = "zoom {0}")
    @ValueSource(ints = {8, 15})
    void given_a_zoom_outside_the_range_when_created_then_it_is_rejected(int zoom) {
        assertThatIllegalArgumentException().isThrownBy(() -> new TileCoordinate(zoom, 0, 0));
    }

    @ParameterizedTest(name = "{0}/{1}/{2}")
    @CsvSource({
        "9, -1, 0",
        "9, 0, -1",
        "9, 512, 0",
        "9, 0, 512",
        "14, -1, 0",
        "14, 0, -1",
        "14, 16384, 0",
        "14, 0, 16384"
    })
    void given_a_position_outside_the_grid_when_created_then_it_is_rejected(int zoom, int x, int y) {
        assertThatIllegalArgumentException().isThrownBy(() -> new TileCoordinate(zoom, x, y));
    }
}
