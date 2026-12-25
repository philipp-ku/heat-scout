package de.heatscout.adapters.importing.wfs;

import de.heatscout.domain.shared.buildingcheck.BuildingCheckArea;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckFact;
import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.domain.shared.heatsupply.SourceReference;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import de.heatscout.usecases.importing.ImportedBuildingCheckArea;
import de.heatscout.usecases.importing.SourceAnomaly;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Collects the areas and anomalies of one building check layer by area key while its features are read (ADR-0015).
 * Every feature becomes one area; how its attributes become a fact is up to the source.
 */
public final class BuildingCheckLayerCollector {

    private final String layerName;
    private final City city;
    private final String sourceId;
    private final int srid;
    private final Function<WfsFeature, FactReading> factReader;
    private final SortedMap<String, ImportedBuildingCheckArea> areasByKey = new TreeMap<>();
    private final SortedMap<String, List<SourceAnomaly>> anomaliesByKey = new TreeMap<>();

    /**
     * Creates an empty collector.
     *
     * @param layerName name of the layer for error messages
     * @param city city of all areas of the layer
     * @param sourceId id of the source in docs/data-sources.md
     * @param srid EPSG code of the source geometries
     * @param factReader reads the fact of a feature
     */
    public BuildingCheckLayerCollector(
            String layerName, City city, String sourceId, int srid, Function<WfsFeature, FactReading> factReader) {
        this.layerName = Objects.requireNonNull(layerName, "layerName must not be null");
        this.city = Objects.requireNonNull(city, "city must not be null");
        this.sourceId = Objects.requireNonNull(sourceId, "sourceId must not be null");
        this.srid = srid;
        this.factReader = Objects.requireNonNull(factReader, "factReader must not be null");
    }

    /**
     * Adds the area of the given feature. An invalid geometry is kept and reported as anomaly.
     *
     * @throws HeatSupplySourceException if the area key was added before or the feature has no polygon geometry
     */
    public void add(WfsFeature feature) {
        String areaKey = feature.areaKey();
        FactReading reading = factReader.apply(feature);
        WfsAreaGeometry geometry = WfsAreaGeometry.of(feature, srid);
        BuildingCheckArea area = new BuildingCheckArea(city, new SourceReference(sourceId, areaKey), reading.fact());
        ImportedBuildingCheckArea imported = new ImportedBuildingCheckArea(area, geometry.areaGeometry());
        if (areasByKey.putIfAbsent(areaKey, imported) != null) {
            throw new HeatSupplySourceException("area key " + areaKey + " occurs more than once in layer " + layerName);
        }
        anomaliesByKey.put(
                areaKey,
                Stream.of(reading.anomaly(), geometry.anomaly())
                        .flatMap(Optional::stream)
                        .toList());
    }

    /** Returns the number of areas added. */
    public int count() {
        return areasByKey.size();
    }

    /** Returns the keys of the areas added. */
    public Set<String> areaKeys() {
        return Collections.unmodifiableSet(areasByKey.keySet());
    }

    /** Returns the areas, sorted by key. */
    public List<ImportedBuildingCheckArea> areas() {
        return List.copyOf(areasByKey.values());
    }

    /** Returns the anomalies, sorted by area key; the one of the value comes before the one of the geometry. */
    public List<SourceAnomaly> anomalies() {
        return anomaliesByKey.values().stream().flatMap(List::stream).toList();
    }

    /**
     * Checks that at least one area was added.
     *
     * @throws HeatSupplySourceException if the layer is empty
     */
    public void requireNotEmpty() {
        if (areasByKey.isEmpty()) {
            throw new HeatSupplySourceException("layer " + layerName + " is empty");
        }
    }

    /**
     * The fact read from a feature.
     *
     * @param fact the fact, without a value if the source gives no usable one
     * @param anomaly the source value if it is unusable
     */
    public record FactReading(BuildingCheckFact fact, Optional<SourceAnomaly> anomaly) {

        public FactReading {
            Objects.requireNonNull(fact, "fact must not be null");
            Objects.requireNonNull(anomaly, "anomaly must not be null");
        }

        /** STUB for #146: a reading with several anomalies, one for each unusable attribute of the feature. */
        public FactReading(BuildingCheckFact fact, List<SourceAnomaly> anomalies) {
            this(fact, Optional.empty());
            throw new UnsupportedOperationException("stub for #146: " + anomalies);
        }

        /** STUB for #146: all anomalies of the feature, in the order they were given. */
        public List<SourceAnomaly> anomalies() {
            throw new UnsupportedOperationException("stub for #146");
        }
    }
}
