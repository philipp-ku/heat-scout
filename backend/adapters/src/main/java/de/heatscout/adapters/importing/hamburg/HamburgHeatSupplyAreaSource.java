package de.heatscout.adapters.importing.hamburg;

import de.heatscout.adapters.importing.wfs.WfsFeature;
import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.domain.shared.heatsupply.HeatSupplyArea;
import de.heatscout.domain.shared.heatsupply.SourceReference;
import de.heatscout.usecases.importing.AreaGeometry;
import de.heatscout.usecases.importing.HeatSupplyAreaSource;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import de.heatscout.usecases.importing.ImportedArea;
import de.heatscout.usecases.importing.License;
import de.heatscout.usecases.importing.SourceAnomaly;
import de.heatscout.usecases.importing.SourceDescription;
import de.heatscout.usecases.importing.SourceReadResult;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.io.WKBWriter;

/**
 * Reads the heat supply areas of Hamburg from the target scenario WFS (DS-HH-04). Each area unit ({@code
 * gebietseinheit}) becomes one area with one target statement for 2040 derived from {@code empfehlung}
 * (ADR-0004).
 */
public final class HamburgHeatSupplyAreaSource implements HeatSupplyAreaSource {

    /** Id of the Hamburg target scenario source in docs/data-sources.md. */
    public static final String SOURCE_ID = "DS-HH-04";

    /** License and attribution of the source as documented in docs/data-sources.md (US-105). */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            new License(
                    "dl-de/by-2-0",
                    "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/by-2-0")),
            Optional.of("Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft"));

    private static final String RECOMMENDATION = "empfehlung";
    private static final int SOURCE_SRID = 25832;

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
     * response is parsed, so the parsed geometries are not kept.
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

    private ImportedArea toImportedArea(WfsFeature feature) {
        HeatSupplyArea area = new HeatSupplyArea(
                City.HAMBURG,
                new SourceReference(SOURCE_ID, feature.areaKey()),
                List.of(mapper.toStatement(recommendationOf(feature))));
        return new ImportedArea(area, geometryOf(feature));
    }

    private static AreaGeometry geometryOf(WfsFeature feature) {
        MultiPolygon geometry = feature.geometry()
                .orElseThrow(() -> new HeatSupplySourceException("area " + feature.areaKey() + " has no geometry"));
        return new AreaGeometry(new WKBWriter(2).write(geometry), SOURCE_SRID);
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
        private final SortedMap<String, SourceAnomaly> anomaliesByKey = new TreeMap<>();

        void add(WfsFeature feature) {
            if (areasByKey.putIfAbsent(feature.areaKey(), toImportedArea(feature)) != null) {
                throw new HeatSupplySourceException("area key " + feature.areaKey() + " occurs more than once");
            }
            unknownRecommendation(feature).ifPresent(anomaly -> anomaliesByKey.put(feature.areaKey(), anomaly));
        }

        int count() {
            return areasByKey.size();
        }

        SourceReadResult result() {
            return new SourceReadResult(List.copyOf(areasByKey.values()), List.copyOf(anomaliesByKey.values()));
        }
    }
}
