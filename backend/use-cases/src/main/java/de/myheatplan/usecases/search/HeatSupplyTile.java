package de.myheatplan.usecases.search;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Mapbox Vector Tile with heat supply areas and the version of the data it was made from. The layer {@link #LAYER} has
 * the areas. The layer {@link #LABEL_LAYER} has one point for each area with a planned heat network, so that a map can
 * label an area once although it is cut at the tile edges; it exists only at the highest zoom level. The constants name
 * the properties of the features, which are the same in both layers (#75, decision 2).
 *
 * @param version version of the data, see {@link HeatSupplyTiles#currentVersion()}
 * @param content the encoded tile; empty if no area lies in the tile
 */
public record HeatSupplyTile(String version, byte[] content) {

    public static final String LAYER = "heat_supply_areas";
    public static final String LABEL_LAYER = "heat_supply_area_labels";

    public static final String CITY = "city";

    /** Years with properties; an area has the properties only for the years its heat plan makes a statement for. */
    public static final List<Integer> YEARS = List.of(2025, 2030, 2035, 2040, 2045);

    /** Name prefixes of the properties per year, completed by the year. */
    public static final String CATEGORY_PREFIX = "category_";

    public static final String EXPECTED_FROM_PREFIX = "expected_from_";
    public static final String EXPECTED_UNTIL_PREFIX = "expected_until_";

    /** Creates the tile with a defensive copy of the content. */
    public HeatSupplyTile {
        Objects.requireNonNull(version, "version");
        content = content.clone();
    }

    /** Returns a copy of the content. */
    @Override
    public byte[] content() {
        return content.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof HeatSupplyTile tile
                && version.equals(tile.version)
                && Arrays.equals(content, tile.content);
    }

    @Override
    public int hashCode() {
        return Objects.hash(version, Arrays.hashCode(content));
    }

    @Override
    public String toString() {
        return "HeatSupplyTile[version=" + version + ", " + content.length + " bytes]";
    }
}
