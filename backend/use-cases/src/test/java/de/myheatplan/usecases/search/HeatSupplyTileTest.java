package de.myheatplan.usecases.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;

/** Heat supply tile with the version of its data (#75): no null values, content defensively copied and compared. */
class HeatSupplyTileTest {

    private static final String VERSION = "3f9a1c0b72de";

    @Test
    void given_a_null_version_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HeatSupplyTile(null, new byte[] {1, 2, 3}));
    }

    @Test
    void given_null_content_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HeatSupplyTile(VERSION, null));
    }

    /** A tile without areas is a valid tile (criterion 2). */
    @Test
    void given_empty_content_when_created_then_it_is_accepted() {
        HeatSupplyTile tile = new HeatSupplyTile(VERSION, new byte[0]);

        assertThat(tile.version()).isEqualTo(VERSION);
        assertThat(tile.content()).isEmpty();
    }

    @Test
    void given_content_that_is_changed_after_creation_when_reading_it_then_the_tile_is_unchanged() {
        byte[] content = {1, 2, 3};
        HeatSupplyTile tile = new HeatSupplyTile(VERSION, content);

        content[0] = 9;

        assertThat(tile.content()).containsExactly(1, 2, 3);
    }

    @Test
    void given_a_tile_when_changing_the_returned_content_then_the_tile_is_unchanged() {
        HeatSupplyTile tile = new HeatSupplyTile(VERSION, new byte[] {1, 2, 3});

        tile.content()[0] = 9;

        assertThat(tile.content()).containsExactly(1, 2, 3);
    }

    @Test
    void given_two_tiles_with_the_same_version_and_content_when_comparing_then_they_are_equal() {
        HeatSupplyTile first = new HeatSupplyTile(VERSION, new byte[] {1, 2, 3});
        HeatSupplyTile second = new HeatSupplyTile(VERSION, new byte[] {1, 2, 3});

        assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
    }

    @Test
    void given_tiles_with_another_version_or_content_when_comparing_then_they_are_not_equal() {
        HeatSupplyTile tile = new HeatSupplyTile(VERSION, new byte[] {1, 2, 3});

        assertThat(tile)
                .isNotEqualTo(new HeatSupplyTile("aaaaaaaaaaaa", new byte[] {1, 2, 3}))
                .isNotEqualTo(new HeatSupplyTile(VERSION, new byte[] {1, 2, 4}));
    }

    @Test
    void given_a_tile_when_converted_to_a_string_then_it_names_the_version() {
        assertThat(new HeatSupplyTile(VERSION, new byte[] {1, 2, 3}).toString()).contains(VERSION);
    }
}
