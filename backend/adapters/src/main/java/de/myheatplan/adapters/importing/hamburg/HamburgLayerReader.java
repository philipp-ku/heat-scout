package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.util.Objects;

/** Reads one building check layer of a Hamburg WFS completely (ADR-0015). */
public final class HamburgLayerReader {

    private final HamburgWfsClient client;
    private final WfsFeatureParser parser;

    /**
     * Creates the reader.
     *
     * @param client client of the layer
     * @param parser parser for the features of the layer
     */
    public HamburgLayerReader(HamburgWfsClient client, WfsFeatureParser parser) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
    }

    /**
     * Adds all features of the layer to the given empty collector.
     *
     * @param layerName name of the layer for error messages
     * @throws HeatSupplySourceException if the layer cannot be read or is empty, the number of its features differs
     *     from the announced count or the collector rejects a feature
     */
    public void readInto(String layerName, BuildingCheckLayerCollector collector) {
        long announcedCount = client.fetchAll(in -> parser.parse(in, collector::add));
        requireComplete(layerName, collector.count(), announcedCount);
    }

    /**
     * Checks that a layer was read completely.
     *
     * @throws HeatSupplySourceException if the layer is empty or the number of its features differs from the announced
     *     count
     */
    static void requireComplete(String layerName, int count, long announcedCount) {
        if (count != announcedCount) {
            throw new HeatSupplySourceException("WFS returned " + count + " features of layer " + layerName
                    + " but announced " + announcedCount + " in the hits response");
        }
        if (count == 0) {
            throw new HeatSupplySourceException("layer " + layerName + " is empty");
        }
    }
}
