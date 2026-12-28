package de.myheatplan.adapters.search.postgis;

import io.github.sebasbaumh.mapbox.vectortile.adapt.jts.MvtReader;
import io.github.sebasbaumh.mapbox.vectortile.adapt.jts.TagKeyValueMapConverter;
import io.github.sebasbaumh.mapbox.vectortile.adapt.jts.model.JtsLayer;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;

/**
 * Test support: decodes Mapbox Vector Tiles (#75, ADR-0006), so that tests check the content of a tile and not its
 * bytes. Not production code.
 */
public final class VectorTiles {

    private VectorTiles() {}

    /** Decodes the uncompressed tile; an empty body is a valid tile without layers. */
    public static DecodedTile decode(byte[] content) {
        try {
            Collection<JtsLayer> layers = MvtReader.loadMvt(
                            new ByteArrayInputStream(content), new GeometryFactory(), new TagKeyValueMapConverter())
                    .getLayers();
            return new DecodedTile(layers.stream().map(VectorTiles::toLayer).toList());
        } catch (IOException e) {
            throw new UncheckedIOException("not a readable vector tile", e);
        }
    }

    private static DecodedLayer toLayer(JtsLayer layer) {
        return new DecodedLayer(
                layer.getName(),
                layer.getExtent(),
                layer.getGeometries().stream().map(VectorTiles::toFeature).toList());
    }

    private static DecodedFeature toFeature(Geometry geometry) {
        Map<String, Object> properties = ((Map<?, ?>) geometry.getUserData())
                .entrySet().stream()
                        .collect(Collectors.toUnmodifiableMap(entry -> (String) entry.getKey(), Map.Entry::getValue));
        return new DecodedFeature(properties, geometry);
    }

    /** A decoded tile with its layers. */
    public record DecodedTile(List<DecodedLayer> layers) {

        /** The features of all layers. */
        public List<DecodedFeature> features() {
            return layers.stream().flatMap(layer -> layer.features().stream()).toList();
        }

        /** The features of the layer with this name; empty if the tile does not have it. */
        public List<DecodedFeature> featuresOf(String layerName) {
            return layers.stream()
                    .filter(layer -> layer.name().equals(layerName))
                    .flatMap(layer -> layer.features().stream())
                    .toList();
        }
    }

    /** A layer with its extent, the number of tile units per side. */
    public record DecodedLayer(String name, int extent, List<DecodedFeature> features) {}

    /** A feature with its properties and its geometry in tile units (x to the east, y to the south). */
    public record DecodedFeature(Map<String, Object> properties, Geometry geometry) {}
}
