package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import de.myheatplan.usecases.importing.AreaGeometry;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.HeatSupplyAreaSource;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedArea;
import de.myheatplan.usecases.importing.SourceAnomaly;
import de.myheatplan.usecases.importing.SourceDescription;
import de.myheatplan.usecases.importing.SourceReadResult;
import java.net.URI;
import java.time.Year;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.WKBWriter;

/**
 * Reads the heat supply areas of Berlin (DS-BER-01) from the WFS {@code waermeplanung}. Each base year
 * comes from its own layer ({@code ae} 2025, {@code ad} 2030, {@code ac} 2035, {@code ab} 2040, {@code
 * aa} 2045), so the import does not rely on the layers carrying the same values. The geometry comes
 * from layer {@code ae}, the network kind of 2045 from {@code wvg_2045_diff} in layer {@code aa}. The
 * layers are joined by the area key {@code schl5} (ADR-0004).
 */
public final class BerlinHeatSupplyAreaSource implements HeatSupplyAreaSource {

    /** Id of the Berlin heat planning source in docs/data-sources.md. */
    public static final String SOURCE_ID = "DS-BER-01";

    /** Data set, license and attribution of the source as documented in docs/data-sources.md (US-105). */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.HEAT_SUPPLY_AREAS,
            new License(
                    "cc-by/4.0",
                    "Creative Commons Namensnennung 4.0 International Public License",
                    URI.create("https://creativecommons.org/licenses/by/4.0/legalcode.de")),
            Optional.of("Abwasserwärme: Berliner Wasserbetriebe / Abwasserwärmepotenzial aus dem Kanalnetz,"
                    + " restliche Daten: Geoportal / Wärmeplanung"));

    /** Namespace of the feature elements of the source. */
    public static final String SOURCE_NAMESPACE = "waermeplanung";

    /** Source attribute that identifies an area in all layers. */
    public static final String AREA_KEY = "schl5";

    /** Source attribute of the geometry. */
    public static final String GEOMETRY = "geom";

    /** EPSG code of the source geometries. */
    public static final int SOURCE_SRID = 25833;

    private static final String NAMESPACE_PREFIX = SOURCE_NAMESPACE + ":";
    private static final String DIFF_ATTRIBUTE = "wvg_2045_diff";
    private static final Year GEOMETRY_YEAR = Year.of(2025);
    private static final Year NETWORK_KIND_YEAR = Year.of(2045);
    private static final Map<Year, String> LAYERS_BY_YEAR = layersByYear();
    private static final Comparator<SourceAnomaly> ANOMALY_ORDER =
            Comparator.comparing(SourceAnomaly::areaKey).thenComparing(SourceAnomaly::field);

    private final BerlinWfsClient client;
    private final WfsFeatureParser parser;
    private final BerlinSupplyValueMapper mapper;

    public BerlinHeatSupplyAreaSource(BerlinWfsClient client, WfsFeatureParser parser, BerlinSupplyValueMapper mapper) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        this.mapper = Objects.requireNonNull(mapper, "mapper must not be null");
    }

    private static Map<Year, String> layersByYear() {
        Map<Year, String> layers = new LinkedHashMap<>();
        layers.put(Year.of(2025), "ae_waermeversorgungsgeb_2025");
        layers.put(Year.of(2030), "ad_waermeversorgungsgeb_2030");
        layers.put(Year.of(2035), "ac_waermeversorgungsgeb_2035");
        layers.put(Year.of(2040), "ab_waermeversorgungsgeb_2040");
        layers.put(Year.of(2045), "aa_waermeversorgungsgeb_2045");
        return Collections.unmodifiableMap(layers);
    }

    /**
     * Reads the five layers completely and joins them by area key.
     *
     * @throws HeatSupplySourceException if a layer cannot be read, an area of layer {@code ae} has no
     *     geometry or an area key occurs twice in one layer
     */
    @Override
    public SourceReadResult read() {
        Map<Year, SortedMap<String, WfsFeature>> layers = new LinkedHashMap<>();
        LAYERS_BY_YEAR.forEach((year, layer) -> layers.put(year, fetchLayer(layer, propertiesOf(year))));
        SortedMap<String, WfsFeature> geometryLayer = layers.get(GEOMETRY_YEAR);
        List<ImportedArea> areas = new ArrayList<>();
        List<SourceAnomaly> anomalies = new ArrayList<>();
        for (String areaKey : geometryLayer.keySet()) {
            Map<Year, Optional<WfsFeature>> features = featuresOf(areaKey, layers);
            areas.add(toImportedArea(geometryLayer.get(areaKey), features));
            anomalies.addAll(anomaliesOf(areaKey, features));
        }
        anomalies.addAll(keysMissingInGeometryLayer(layers));
        anomalies.sort(ANOMALY_ORDER);
        return new SourceReadResult(areas, anomalies);
    }

    private static List<String> propertiesOf(Year year) {
        List<String> properties = new ArrayList<>(List.of(AREA_KEY, supplyAttribute(year)));
        if (GEOMETRY_YEAR.equals(year)) {
            properties.add(GEOMETRY);
        }
        if (NETWORK_KIND_YEAR.equals(year)) {
            properties.add(DIFF_ATTRIBUTE);
        }
        return properties;
    }

    private SortedMap<String, WfsFeature> fetchLayer(String layer, List<String> propertyNames) {
        SortedMap<String, WfsFeature> featuresByKey = new TreeMap<>();
        for (String page : client.fetchAll(NAMESPACE_PREFIX + layer, propertyNames)) {
            for (WfsFeature feature : parser.parse(page)) {
                if (featuresByKey.putIfAbsent(feature.areaKey(), feature) != null) {
                    throw new HeatSupplySourceException(
                            "area key " + feature.areaKey() + " occurs more than once in layer " + layer);
                }
            }
        }
        return featuresByKey;
    }

    private static Map<Year, Optional<WfsFeature>> featuresOf(
            String areaKey, Map<Year, SortedMap<String, WfsFeature>> layers) {
        Map<Year, Optional<WfsFeature>> features = new LinkedHashMap<>();
        layers.forEach((year, layer) -> features.put(year, Optional.ofNullable(layer.get(areaKey))));
        return features;
    }

    private ImportedArea toImportedArea(WfsFeature geometryFeature, Map<Year, Optional<WfsFeature>> features) {
        Optional<NetworkKind> networkKind =
                features.get(NETWORK_KIND_YEAR).flatMap(feature -> mapper.networkKindOf(diffValueOf(feature)));
        List<SupplyStatement> outlook = new ArrayList<>();
        features.forEach((year, feature) ->
                outlook.add(mapper.toStatement(year, supplyValueOf(feature, year), networkKindFor(year, networkKind))));
        HeatSupplyArea area =
                new HeatSupplyArea(City.BERLIN, new SourceReference(SOURCE_ID, geometryFeature.areaKey()), outlook);
        return new ImportedArea(area, geometryOf(geometryFeature));
    }

    private static Optional<NetworkKind> networkKindFor(Year year, Optional<NetworkKind> networkKind) {
        return NETWORK_KIND_YEAR.equals(year) ? networkKind : Optional.empty();
    }

    private static AreaGeometry geometryOf(WfsFeature geometryFeature) {
        MultiPolygon geometry = geometryFeature
                .geometry()
                .filter(MultiPolygon.class::isInstance)
                .map(MultiPolygon.class::cast)
                .orElseThrow(() -> new HeatSupplySourceException("area " + geometryFeature.areaKey() + " in layer "
                        + LAYERS_BY_YEAR.get(GEOMETRY_YEAR) + " has no polygon geometry"));
        return new AreaGeometry(new WKBWriter(2).write(geometry), SOURCE_SRID);
    }

    private List<SourceAnomaly> anomaliesOf(String areaKey, Map<Year, Optional<WfsFeature>> features) {
        List<SourceAnomaly> anomalies = new ArrayList<>();
        features.forEach((year, feature) -> {
            if (feature.isEmpty()) {
                anomalies.add(new SourceAnomaly(areaKey, LAYERS_BY_YEAR.get(year), SourceAnomaly.MISSING));
                return;
            }
            Optional<String> value = supplyValueOf(feature, year);
            if (!mapper.isKnownSupplyValue(value)) {
                anomalies.add(new SourceAnomaly(areaKey, supplyAttribute(year), value.orElseThrow()));
            }
        });
        features.get(NETWORK_KIND_YEAR).flatMap(this::unknownDiffValue).ifPresent(anomalies::add);
        return anomalies;
    }

    private Optional<SourceAnomaly> unknownDiffValue(WfsFeature networkFeature) {
        Optional<String> diffValue = diffValueOf(networkFeature);
        return mapper.isKnownDiffValue(diffValue)
                ? Optional.empty()
                : Optional.of(new SourceAnomaly(networkFeature.areaKey(), DIFF_ATTRIBUTE, diffValue.orElseThrow()));
    }

    /** Area keys of other layers without a geometry in layer ae: reported once each, not imported. */
    private static List<SourceAnomaly> keysMissingInGeometryLayer(Map<Year, SortedMap<String, WfsFeature>> layers) {
        Set<String> geometryKeys = layers.get(GEOMETRY_YEAR).keySet();
        return layers.values().stream()
                .flatMap(layer -> layer.keySet().stream())
                .filter(areaKey -> !geometryKeys.contains(areaKey))
                .distinct()
                .map(areaKey -> new SourceAnomaly(areaKey, LAYERS_BY_YEAR.get(GEOMETRY_YEAR), SourceAnomaly.MISSING))
                .toList();
    }

    private static Optional<String> supplyValueOf(Optional<WfsFeature> feature, Year year) {
        return feature.flatMap(present -> present.value(supplyAttribute(year)));
    }

    private static Optional<String> diffValueOf(WfsFeature networkFeature) {
        return networkFeature.value(DIFF_ATTRIBUTE);
    }

    private static String supplyAttribute(Year year) {
        return "wvg_" + year;
    }
}
