package de.heatscout.adapters.importing.berlin;

import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.domain.shared.heatsupply.HeatSupplyArea;
import de.heatscout.domain.shared.heatsupply.NetworkKind;
import de.heatscout.domain.shared.heatsupply.SourceReference;
import de.heatscout.domain.shared.heatsupply.SupplyStatement;
import de.heatscout.usecases.importing.AreaGeometry;
import de.heatscout.usecases.importing.HeatSupplyAreaSource;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import de.heatscout.usecases.importing.ImportedArea;
import de.heatscout.usecases.importing.SourceAnomaly;
import de.heatscout.usecases.importing.SourceReadResult;
import java.time.Year;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.WKBWriter;

/**
 * Reads the heat supply areas of Berlin (DS-BER-01) from the WFS {@code waermeplanung}: the supply
 * statements for 2025 to 2045 and the geometry from layer {@code ae}, the network kind of 2045 from
 * layer {@code aa}, joined by the area key {@code schl5} (ADR-0004).
 */
public final class BerlinHeatSupplyAreaSource implements HeatSupplyAreaSource {

    private static final String SOURCE_ID = "DS-BER-01";
    private static final String NAMESPACE_PREFIX = BerlinWfsFeatureParser.SOURCE_NAMESPACE + ":";
    private static final String SUPPLY_LAYER = "ae_waermeversorgungsgeb_2025";
    private static final String NETWORK_LAYER = "aa_waermeversorgungsgeb_2045";
    private static final List<String> SUPPLY_PROPERTIES =
            List.of("schl5", "wvg_2025", "wvg_2030", "wvg_2035", "wvg_2040", "wvg_2045", "geom");
    private static final String DIFF_ATTRIBUTE = "wvg_2045_diff";
    private static final List<String> NETWORK_PROPERTIES = List.of("schl5", DIFF_ATTRIBUTE);
    private static final List<Year> REFERENCE_YEARS =
            Stream.of(2025, 2030, 2035, 2040, 2045).map(Year::of).toList();
    private static final Year NETWORK_KIND_YEAR = Year.of(2045);
    private static final String MISSING = "missing";
    private static final int SOURCE_SRID = 25833;
    private static final Comparator<SourceAnomaly> ANOMALY_ORDER =
            Comparator.comparing(SourceAnomaly::areaKey).thenComparing(SourceAnomaly::field);

    private final BerlinWfsClient client;
    private final BerlinWfsFeatureParser parser;
    private final BerlinSupplyValueMapper mapper;

    public BerlinHeatSupplyAreaSource(
            BerlinWfsClient client, BerlinWfsFeatureParser parser, BerlinSupplyValueMapper mapper) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        this.mapper = Objects.requireNonNull(mapper, "mapper must not be null");
    }

    /**
     * Reads both layers completely and joins them by area key.
     *
     * @throws HeatSupplySourceException if a layer cannot be read, an area of layer {@code ae} has no
     *     geometry or an area key occurs twice in one layer
     */
    @Override
    public SourceReadResult read() {
        SortedMap<String, BerlinWfsFeature> supplyFeatures = fetchLayer(SUPPLY_LAYER, SUPPLY_PROPERTIES);
        SortedMap<String, BerlinWfsFeature> networkFeatures = fetchLayer(NETWORK_LAYER, NETWORK_PROPERTIES);
        List<ImportedArea> areas = new ArrayList<>();
        List<SourceAnomaly> anomalies = new ArrayList<>();
        supplyFeatures.values().forEach(supplyFeature -> {
            Optional<BerlinWfsFeature> networkFeature =
                    Optional.ofNullable(networkFeatures.get(supplyFeature.areaKey()));
            areas.add(toImportedArea(supplyFeature, networkFeature));
            anomalies.addAll(anomaliesOf(supplyFeature, networkFeature));
        });
        anomalies.addAll(keysMissingInSupplyLayer(supplyFeatures, networkFeatures));
        anomalies.sort(ANOMALY_ORDER);
        return new SourceReadResult(areas, anomalies);
    }

    private SortedMap<String, BerlinWfsFeature> fetchLayer(String layer, List<String> propertyNames) {
        SortedMap<String, BerlinWfsFeature> featuresByKey = new TreeMap<>();
        for (String page : client.fetchAll(NAMESPACE_PREFIX + layer, propertyNames)) {
            for (BerlinWfsFeature feature : parser.parse(page)) {
                if (featuresByKey.putIfAbsent(feature.areaKey(), feature) != null) {
                    throw new HeatSupplySourceException(
                            "area key " + feature.areaKey() + " occurs more than once in layer " + layer);
                }
            }
        }
        return featuresByKey;
    }

    private ImportedArea toImportedArea(BerlinWfsFeature supplyFeature, Optional<BerlinWfsFeature> networkFeature) {
        Optional<NetworkKind> networkKind =
                networkFeature.flatMap(feature -> mapper.networkKindOf(diffValueOf(feature)));
        List<SupplyStatement> outlook = REFERENCE_YEARS.stream()
                .map(year -> mapper.toStatement(
                        year, supplyFeature.value(supplyAttribute(year)), networkKindFor(year, networkKind)))
                .toList();
        HeatSupplyArea area =
                new HeatSupplyArea(City.BERLIN, new SourceReference(SOURCE_ID, supplyFeature.areaKey()), outlook);
        return new ImportedArea(area, geometryOf(supplyFeature));
    }

    private static Optional<NetworkKind> networkKindFor(Year year, Optional<NetworkKind> networkKind) {
        return NETWORK_KIND_YEAR.equals(year) ? networkKind : Optional.empty();
    }

    private static AreaGeometry geometryOf(BerlinWfsFeature supplyFeature) {
        MultiPolygon geometry = supplyFeature
                .geometry()
                .orElseThrow(() -> new HeatSupplySourceException(
                        "area " + supplyFeature.areaKey() + " in layer " + SUPPLY_LAYER + " has no geometry"));
        return new AreaGeometry(new WKBWriter(2).write(geometry), SOURCE_SRID);
    }

    private List<SourceAnomaly> anomaliesOf(BerlinWfsFeature supplyFeature, Optional<BerlinWfsFeature> networkFeature) {
        String areaKey = supplyFeature.areaKey();
        List<SourceAnomaly> anomalies = new ArrayList<>();
        for (Year year : REFERENCE_YEARS) {
            Optional<String> value = supplyFeature.value(supplyAttribute(year));
            if (!mapper.isKnownSupplyValue(value)) {
                anomalies.add(new SourceAnomaly(areaKey, supplyAttribute(year), value.orElseThrow()));
            }
        }
        networkFeature.ifPresentOrElse(
                feature -> unknownDiffValue(feature).ifPresent(anomalies::add),
                () -> anomalies.add(new SourceAnomaly(areaKey, NETWORK_LAYER, MISSING)));
        return anomalies;
    }

    private Optional<SourceAnomaly> unknownDiffValue(BerlinWfsFeature networkFeature) {
        Optional<String> diffValue = diffValueOf(networkFeature);
        return mapper.isKnownDiffValue(diffValue)
                ? Optional.empty()
                : Optional.of(new SourceAnomaly(networkFeature.areaKey(), DIFF_ATTRIBUTE, diffValue.orElseThrow()));
    }

    private static List<SourceAnomaly> keysMissingInSupplyLayer(
            Map<String, BerlinWfsFeature> supplyFeatures, Map<String, BerlinWfsFeature> networkFeatures) {
        return networkFeatures.keySet().stream()
                .filter(areaKey -> !supplyFeatures.containsKey(areaKey))
                .map(areaKey -> new SourceAnomaly(areaKey, SUPPLY_LAYER, MISSING))
                .toList();
    }

    private static Optional<String> diffValueOf(BerlinWfsFeature networkFeature) {
        return networkFeature.value(DIFF_ATTRIBUTE);
    }

    private static String supplyAttribute(Year year) {
        return "wvg_" + year;
    }
}
