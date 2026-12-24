package de.heatscout.adapters.importing.hamburg;

import de.heatscout.adapters.importing.wfs.WfsFeature;
import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.domain.shared.heatsupply.HeatSupplyArea;
import de.heatscout.domain.shared.heatsupply.SourceReference;
import de.heatscout.usecases.importing.AreaGeometry;
import de.heatscout.usecases.importing.DataSet;
import de.heatscout.usecases.importing.HeatSupplyAreaSource;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import de.heatscout.usecases.importing.ImportedArea;
import de.heatscout.usecases.importing.License;
import de.heatscout.usecases.importing.SourceAnomaly;
import de.heatscout.usecases.importing.SourceDescription;
import de.heatscout.usecases.importing.SourceReadResult;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.WKBWriter;
import org.locationtech.jts.operation.valid.IsValidOp;

/**
 * Reads the heat supply areas of Hamburg from the target scenario WFS (DS-HH-04). Each area unit ({@code
 * gebietseinheit}) becomes one area with one target statement for 2040 derived from {@code empfehlung}
 * (ADR-0004).
 */
public final class HamburgHeatSupplyAreaSource implements HeatSupplyAreaSource {

    /** Id of the Hamburg target scenario source in docs/data-sources.md. */
    public static final String SOURCE_ID = "DS-HH-04";

    /** Data set, license and attribution of the source as documented in docs/data-sources.md (US-105). */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.HEAT_SUPPLY_AREAS,
            new License(
                    "dl-de/by-2-0",
                    "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/by-2-0")),
            Optional.of("Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft"));

    /** Namespace of the feature elements of the source. */
    public static final String SOURCE_NAMESPACE = "https://registry.gdi-de.org/id/de.hh.up";

    /** Source attribute that identifies an area unit. */
    public static final String AREA_KEY = "gebietseinheit";

    /** Source attribute of the geometry. */
    public static final String GEOMETRY = "geom";

    /** EPSG code of the source geometries. */
    public static final int SOURCE_SRID = 25832;

    private static final String RECOMMENDATION = "empfehlung";

    private final HamburgWfsClient client;
    private final WfsFeatureParser parser;
    private final HamburgTargetScenarioMapper mapper;

    public HamburgHeatSupplyAreaSource(
            HamburgWfsClient client, WfsFeatureParser parser, HamburgTargetScenarioMapper mapper) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        this.mapper = Objects.requireNonNull(mapper, "mapper must not be null");
    }

    /**
     * Reads the whole layer; areas and anomalies are sorted by area key. Each feature is converted while the
     * response is parsed, so the parsed geometries are not kept. Invalid geometries are passed on unchanged
     * and reported as anomaly; they are repaired at storage.
     *
     * @throws HeatSupplySourceException if the layer cannot be read, the number of features differs from
     *     the announced count, an area key occurs twice or an area has no geometry
     */
    @Override
    public SourceReadResult read() {
        AreaCollector collector = new AreaCollector();
        long announcedCount = client.fetchAll(in -> parser.parse(in, collector::add));
        requireAnnouncedCount(collector.count(), announcedCount);
        return collector.result();
    }

    private static void requireAnnouncedCount(int parsed, long announced) {
        if (parsed != announced) {
            throw new HeatSupplySourceException(
                    "WFS returned " + parsed + " features but announced " + announced + " in the hits response");
        }
    }

    private ImportedArea toImportedArea(WfsFeature feature, MultiPolygon geometry) {
        HeatSupplyArea area = new HeatSupplyArea(
                City.HAMBURG,
                new SourceReference(SOURCE_ID, feature.areaKey()),
                List.of(mapper.toStatement(recommendationOf(feature))));
        return new ImportedArea(area, new AreaGeometry(new WKBWriter(2).write(geometry), SOURCE_SRID));
    }

    private static MultiPolygon geometryOf(WfsFeature feature) {
        return feature.geometry()
                .filter(MultiPolygon.class::isInstance)
                .map(MultiPolygon.class::cast)
                .orElseThrow(
                        () -> new HeatSupplySourceException("area " + feature.areaKey() + " has no polygon geometry"));
    }

    private static Optional<SourceAnomaly> invalidGeometry(String areaKey, MultiPolygon geometry) {
        return Optional.ofNullable(new IsValidOp(geometry).getValidationError())
                .map(error -> new SourceAnomaly(areaKey, SourceAnomaly.GEOMETRY_FIELD, error.getMessage()));
    }

    private Optional<SourceAnomaly> unknownRecommendation(WfsFeature feature) {
        Optional<String> recommendation = recommendationOf(feature);
        return mapper.isKnown(recommendation)
                ? Optional.empty()
                : Optional.of(new SourceAnomaly(feature.areaKey(), RECOMMENDATION, recommendation.orElseThrow()));
    }

    private static Optional<String> recommendationOf(WfsFeature feature) {
        return feature.value(RECOMMENDATION);
    }

    /** Collects the converted areas and the anomalies by area key while the response is parsed. */
    private final class AreaCollector {

        private final SortedMap<String, ImportedArea> areasByKey = new TreeMap<>();
        private final SortedMap<String, List<SourceAnomaly>> anomaliesByKey = new TreeMap<>();

        void add(WfsFeature feature) {
            String areaKey = feature.areaKey();
            MultiPolygon geometry = geometryOf(feature);
            if (areasByKey.putIfAbsent(areaKey, toImportedArea(feature, geometry)) != null) {
                throw new HeatSupplySourceException("area key " + areaKey + " occurs more than once");
            }
            List<SourceAnomaly> anomalies = new ArrayList<>();
            unknownRecommendation(feature).ifPresent(anomalies::add);
            invalidGeometry(areaKey, geometry).ifPresent(anomalies::add);
            if (!anomalies.isEmpty()) {
                anomaliesByKey.put(areaKey, anomalies);
            }
        }

        int count() {
            return areasByKey.size();
        }

        SourceReadResult result() {
            List<SourceAnomaly> anomalies =
                    anomaliesByKey.values().stream().flatMap(List::stream).toList();
            return new SourceReadResult(List.copyOf(areasByKey.values()), anomalies);
        }
    }
}
