package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector;
import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.importing.BuildingCheckSource;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedBuildingCheckArea;
import de.myheatplan.usecases.importing.SourceAnomaly;
import de.myheatplan.usecases.importing.SourceDescription;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Reads the predominant building type and building age of Berlin from the heat planning WFS (DS-BER-01): one layer
 * per fact, both with one feature per RBS block ({@code blocknr}). A block can occur in only one of the layers and its
 * geometry can differ between them, so each layer has its own areas (ADR-0015).
 */
public final class BerlinBuildingSource implements BuildingCheckSource {

    /** Id of the source in docs/data-sources.md; the service is the one of the heat supply areas. */
    public static final String SOURCE_ID = BerlinHeatSupplyAreaSource.SOURCE_ID;

    /** Data set, license and attribution of the source as documented in docs/data-sources.md (US-105). */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.BUILDINGS,
            BerlinHeatSupplyAreaSource.DESCRIPTION.license(),
            BerlinHeatSupplyAreaSource.DESCRIPTION.attributionText());

    /** Namespace of the feature elements of the source. */
    public static final String SOURCE_NAMESPACE = BerlinHeatSupplyAreaSource.SOURCE_NAMESPACE;

    /** Source attribute that identifies a block in both layers. */
    public static final String AREA_KEY = "blocknr";

    /** Source attribute of the geometry. */
    public static final String GEOMETRY = "geom";

    /** EPSG code of the source geometries. */
    public static final int SOURCE_SRID = 25833;

    private static final String NAMESPACE_PREFIX = SOURCE_NAMESPACE + ":";

    private final BerlinWfsClient client;
    private final WfsFeatureParser parser;
    private final Layer<?> buildingTypeLayer;
    private final Layer<?> buildingAgeLayer;

    /**
     * Creates the source.
     *
     * @param client client of the heat planning WFS, sorted by {@link #AREA_KEY}
     * @param parser parser for the features of both layers
     * @param mapper mapper of the source values
     */
    public BerlinBuildingSource(BerlinWfsClient client, WfsFeatureParser parser, BerlinBuildingValueMapper mapper) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        Objects.requireNonNull(mapper, "mapper must not be null");
        this.buildingTypeLayer =
                new Layer<>("br_gebaeudetyp", "hauptgebaeudetyp", mapper::toTypeCategory, BuildingType::new);
        this.buildingAgeLayer = new Layer<>("bs_baualter", "ueberwiegendes_bj", mapper::toAgeClass, BuildingAge::new);
    }

    /**
     * Reads both layers completely and then hands over one batch per layer: the areas of the building type layer, then
     * those of the building age layer, each sorted by block key. An absent value stays missing; a value that is not listed is treated as missing and
     * reported as anomaly, like an invalid geometry. A block that occurs in only one layer is normal in the source
     * and no anomaly.
     *
     * @throws HeatSupplySourceException if a layer cannot be read completely or is empty, a block key occurs twice in
     *     it or a block has no geometry
     */
    @Override
    public List<SourceAnomaly> read(Consumer<List<ImportedBuildingCheckArea>> batchConsumer) {
        BuildingCheckLayerCollector buildingTypes = read(buildingTypeLayer);
        BuildingCheckLayerCollector buildingAges = read(buildingAgeLayer);
        batchConsumer.accept(buildingTypes.areas());
        batchConsumer.accept(buildingAges.areas());
        return Stream.of(buildingTypes, buildingAges)
                .flatMap(layer -> layer.anomalies().stream())
                .toList();
    }

    private BuildingCheckLayerCollector read(Layer<?> layer) {
        BuildingCheckLayerCollector collector =
                new BuildingCheckLayerCollector(layer.name(), City.BERLIN, SOURCE_ID, SOURCE_SRID, layer::readFact);
        client.fetchPages(
                NAMESPACE_PREFIX + layer.name(),
                List.of(AREA_KEY, layer.valueAttribute(), GEOMETRY),
                page -> parser.parse(page).forEach(collector::add));
        collector.requireNotEmpty();
        return collector;
    }

    /** One layer of the source with the attribute that holds its values and their conversion to a fact. */
    private record Layer<V>(
            String name,
            String valueAttribute,
            Function<String, Optional<V>> toValue,
            Function<Optional<V>, BuildingCheckFact> toFact) {

        FactReading readFact(WfsFeature feature) {
            Optional<String> sourceValue = feature.value(valueAttribute);
            Optional<V> value = sourceValue.flatMap(toValue);
            Optional<SourceAnomaly> anomaly = value.isPresent()
                    ? Optional.empty()
                    : sourceValue.map(unlisted -> new SourceAnomaly(feature.areaKey(), valueAttribute, unlisted));
            return new FactReading(toFact.apply(value), anomaly);
        }
    }
}
