package de.myheatplan.usecases.search;

/** Port: delivers the heat supply areas of the active data versions as vector tiles (ADR-0006). */
public interface HeatSupplyTiles {

    /**
     * Returns the version of the tiles: opaque, safe in a URL, and different as soon as new heat supply areas become
     * active or the content of the tiles changes in another way.
     */
    String currentVersion();

    /** Returns the tile together with the version of exactly the data it contains. */
    HeatSupplyTile tileAt(TileCoordinate coordinate);
}
