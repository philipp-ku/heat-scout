package de.heatscout.adapters.importing.hamburg;

import de.heatscout.adapters.importing.wfs.WfsAreaGeometry;
import de.heatscout.adapters.importing.wfs.WfsFeature;
import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckArea;
import de.heatscout.domain.shared.buildingcheck.HeatPumpPotential;
import de.heatscout.domain.shared.buildingcheck.HeatPumpType;
import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.domain.shared.heatsupply.SourceReference;
import de.heatscout.usecases.importing.BuildingCheckReadResult;
import de.heatscout.usecases.importing.BuildingCheckSource;
import de.heatscout.usecases.importing.DataSet;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import de.heatscout.usecases.importing.ImportedBuildingCheckArea;
import de.heatscout.usecases.importing.License;
import de.heatscout.usecases.importing.SourceAnomaly;
import de.heatscout.usecases.importing.SourceDescription;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Reads the heat pump potential of Hamburg (DS-HH-03): one layer for ground-source and one for air-source heat
 * pumps, both with the same area units ({@code gebietskennung}). Each feature becomes one area with the share of
 * buildings that could theoretically be heated with this heat pump type (ADR-0015).
 */
public final class HamburgHeatPumpPotentialSource implements BuildingCheckSource {

    /** Id of the Hamburg heat pump potential source in docs/data-sources.md. */
    public static final String SOURCE_ID = "DS-HH-03";

    /** Data set, license and attribution of the source as documented in docs/data-sources.md (US-105). */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.HEAT_PUMP_POTENTIAL,
            new License(
                    "dl-de/by-2-0",
                    "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/by-2-0")),
            Optional.of("Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft"));

    /** Namespace of the feature elements of the source. */
    public static final String SOURCE_NAMESPACE = "https://registry.gdi-de.org/id/de.hh.up";

    /** Source attribute that identifies an area unit in both layers. */
    public static final String AREA_KEY = "gebietskennung";

    /** Source attribute of the geometry. */
    public static final String GEOMETRY = "geom";

    /** EPSG code of the source geometries. */
    public static final int SOURCE_SRID = 25832;

    private static final String GROUND_SOURCE_LAYER = "erdwaermepumpenpotenzial";
    private static final String AIR_SOURCE_LAYER = "luftwaermepumpenpotenzial";
    private static final String TYPE_NAME_PREFIX = "de.hh.up:";

    /** Layer of the ground-source heat pump potential. */
    public static final String GROUND_SOURCE_TYPE_NAME = TYPE_NAME_PREFIX + GROUND_SOURCE_LAYER;

    /** Layer of the air-source heat pump potential. */
    public static final String AIR_SOURCE_TYPE_NAME = TYPE_NAME_PREFIX + AIR_SOURCE_LAYER;

    /** Properties to request from both layers; empty for all. */
    public static final List<String> PROPERTY_NAMES = List.of();

    private static final Pattern SHARE = Pattern.compile("\\d{1,3}");
    private static final int MAX_SHARE = 100;

    private final Layer groundSourceLayer;
    private final Layer airSourceLayer;
    private final WfsFeatureParser parser;

    /**
     * Creates the source.
     *
     * @param groundSourceClient client of the layer {@link #GROUND_SOURCE_TYPE_NAME}
     * @param airSourceClient client of the layer {@link #AIR_SOURCE_TYPE_NAME}
     * @param parser parser for the features of both layers
     */
    public HamburgHeatPumpPotentialSource(
            HamburgWfsClient groundSourceClient, HamburgWfsClient airSourceClient, WfsFeatureParser parser) {
        this.groundSourceLayer = new Layer(
                GROUND_SOURCE_LAYER,
                "potenzial_erdwaermepumpen",
                HeatPumpType.GROUND_SOURCE,
                Objects.requireNonNull(groundSourceClient, "groundSourceClient must not be null"));
        this.airSourceLayer = new Layer(
                AIR_SOURCE_LAYER,
                "potenzial_luftwaermepumpen",
                HeatPumpType.AIR_SOURCE,
                Objects.requireNonNull(airSourceClient, "airSourceClient must not be null"));
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
    }

    /**
     * Reads both layers completely: the areas of the ground source layer, then those of the air source layer, each
     * sorted by area key. An absent value is expected in the source and stays missing; a value that is no integer
     * from 0 to 100 is treated as missing and reported as anomaly, like an invalid geometry and an area key that
     * occurs in only one of the layers.
     *
     * @throws HeatSupplySourceException if a layer cannot be read or is empty, the number of its features differs
     *     from the announced count, an area key occurs twice in it or an area has no geometry
     */
    @Override
    public BuildingCheckReadResult read() {
        LayerContent groundSource = read(groundSourceLayer);
        LayerContent airSource = read(airSourceLayer);
        return new BuildingCheckReadResult(
                Stream.of(groundSource, airSource).flatMap(LayerContent::areas).toList(),
                Stream.of(
                                groundSource.anomalies(),
                                airSource.anomalies(),
                                keysInOnlyOneLayer(groundSource.areaKeys(), airSource.areaKeys()))
                        .flatMap(anomalies -> anomalies)
                        .toList());
    }

    private LayerContent read(Layer layer) {
        LayerContent content = new LayerContent(layer);
        long announcedCount = layer.client().fetchAll(in -> parser.parse(in, content::add));
        content.requireComplete(announcedCount);
        return content;
    }

    /** One anomaly per area key that is missing in one layer, with the name of that layer, sorted by key. */
    private static Stream<SourceAnomaly> keysInOnlyOneLayer(Set<String> groundSourceKeys, Set<String> airSourceKeys) {
        SortedMap<String, String> missingLayerByKey = new TreeMap<>();
        airSourceKeys.stream()
                .filter(key -> !groundSourceKeys.contains(key))
                .forEach(key -> missingLayerByKey.put(key, GROUND_SOURCE_LAYER));
        groundSourceKeys.stream()
                .filter(key -> !airSourceKeys.contains(key))
                .forEach(key -> missingLayerByKey.put(key, AIR_SOURCE_LAYER));
        return missingLayerByKey.entrySet().stream()
                .map(missing -> new SourceAnomaly(missing.getKey(), missing.getValue(), SourceAnomaly.MISSING));
    }

    private static OptionalInt parseShare(String value) {
        if (!SHARE.matcher(value).matches()) {
            return OptionalInt.empty();
        }
        int share = Integer.parseInt(value);
        return share <= MAX_SHARE ? OptionalInt.of(share) : OptionalInt.empty();
    }

    /** One layer of the source with the attribute that holds its values. */
    private record Layer(String name, String valueAttribute, HeatPumpType type, HamburgWfsClient client) {}

    /** Collects the converted areas and the anomalies of one layer by area key while the response is parsed. */
    private static final class LayerContent {

        private final Layer layer;
        private final SortedMap<String, ImportedBuildingCheckArea> areasByKey = new TreeMap<>();
        private final SortedMap<String, List<SourceAnomaly>> anomaliesByKey = new TreeMap<>();

        LayerContent(Layer layer) {
            this.layer = layer;
        }

        void add(WfsFeature feature) {
            String areaKey = feature.areaKey();
            Optional<String> value = feature.value(layer.valueAttribute());
            OptionalInt share =
                    value.map(HamburgHeatPumpPotentialSource::parseShare).orElseGet(OptionalInt::empty);
            WfsAreaGeometry geometry = WfsAreaGeometry.of(feature, SOURCE_SRID);
            if (areasByKey.putIfAbsent(areaKey, toImportedArea(areaKey, share, geometry)) != null) {
                throw new HeatSupplySourceException(
                        "area key " + areaKey + " occurs more than once in layer " + layer.name());
            }
            List<SourceAnomaly> anomalies = new ArrayList<>();
            if (share.isEmpty()) {
                value.map(unusable -> new SourceAnomaly(areaKey, layer.valueAttribute(), unusable))
                        .ifPresent(anomalies::add);
            }
            geometry.anomaly().ifPresent(anomalies::add);
            anomaliesByKey.put(areaKey, anomalies);
        }

        void requireComplete(long announcedCount) {
            if (areasByKey.size() != announcedCount) {
                throw new HeatSupplySourceException("WFS returned " + areasByKey.size() + " features of layer "
                        + layer.name() + " but announced " + announcedCount + " in the hits response");
            }
            if (areasByKey.isEmpty()) {
                throw new HeatSupplySourceException("layer " + layer.name() + " is empty");
            }
        }

        Set<String> areaKeys() {
            return areasByKey.keySet();
        }

        Stream<ImportedBuildingCheckArea> areas() {
            return areasByKey.values().stream();
        }

        Stream<SourceAnomaly> anomalies() {
            return anomaliesByKey.values().stream().flatMap(List::stream);
        }

        private ImportedBuildingCheckArea toImportedArea(String areaKey, OptionalInt share, WfsAreaGeometry geometry) {
            BuildingCheckArea area = new BuildingCheckArea(
                    City.HAMBURG, new SourceReference(SOURCE_ID, areaKey), new HeatPumpPotential(layer.type(), share));
            return new ImportedBuildingCheckArea(area, geometry.areaGeometry());
        }
    }
}
