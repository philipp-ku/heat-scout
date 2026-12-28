package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.importing.BuildingCheckSource;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedBuildingCheckArea;
import de.myheatplan.usecases.importing.SourceAnomaly;
import de.myheatplan.usecases.importing.SourceDescription;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Reads the solar potential of every Berlin building (DS-BER-04) page by page, sorted by the building key {@code id},
 * and hands each page over as one batch (US-306, ADR-0015). Only the keys and anomalies of the earlier pages are kept
 * in memory, never their areas.
 */
public final class BerlinSolarPotentialSource implements BuildingCheckSource {

    /** Id of the Berlin solar potential source in docs/data-sources.md. */
    public static final String SOURCE_ID = "DS-BER-04";

    /**
     * Data set, license and attribution of the source as documented in docs/data-sources.md (US-105); the license is
     * the one of the address points, and the credit is voluntary.
     */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.SOLAR_POTENTIAL,
            BerlinAddressSource.DESCRIPTION.license(),
            Optional.of("Geoportal Berlin / Solarpotenzial - Solarrechner (Umweltatlas)"));

    /** Namespace of the feature elements of the source. */
    public static final String SOURCE_NAMESPACE = "ua_solarpotenzial_solarrechner";

    /** Source attribute that identifies a building. */
    public static final String AREA_KEY = "id";

    /** Source attribute of the geometry. */
    public static final String GEOMETRY = "geom";

    /** EPSG code of the source geometries. */
    public static final int SOURCE_SRID = 25833;

    private static final String LAYER = "c_gebaeude";
    private static final String TYPE_NAME = SOURCE_NAMESPACE + ":" + LAYER;
    private static final List<String> PROPERTY_NAMES = Stream.of(
                    List.of(AREA_KEY), BerlinSolarPotentialValueMapper.ATTRIBUTES, List.of(GEOMETRY))
            .flatMap(List::stream)
            .toList();

    private final BerlinWfsClient client;
    private final WfsFeatureParser parser;
    private final BerlinSolarPotentialValueMapper mapper;

    /**
     * Creates the source.
     *
     * @param client client of the solar potential WFS, sorted by {@link #AREA_KEY}
     * @param parser parser for the features of the layer
     * @param mapper mapper of the source values
     */
    public BerlinSolarPotentialSource(
            BerlinWfsClient client, WfsFeatureParser parser, BerlinSolarPotentialValueMapper mapper) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        this.mapper = Objects.requireNonNull(mapper, "mapper must not be null");
    }

    /**
     * Reads all buildings and hands over the areas of each page as one batch before the next page is requested. An
     * unusable value is treated as missing and reported as anomaly, like an invalid geometry.
     *
     * @throws HeatSupplySourceException if a page cannot be read, the pages are inconsistent, the layer is empty, a
     *     building key occurs twice or a building has no geometry
     */
    @Override
    public List<SourceAnomaly> read(Consumer<List<ImportedBuildingCheckArea>> batchConsumer) {
        Set<String> seenKeys = new HashSet<>();
        List<SourceAnomaly> anomalies = new ArrayList<>();
        client.fetchPages(TYPE_NAME, PROPERTY_NAMES, page -> {
            BuildingCheckLayerCollector buildings = collect(page);
            requireNewKeys(seenKeys, buildings.areaKeys());
            anomalies.addAll(buildings.anomalies());
            batchConsumer.accept(buildings.areas());
        });
        requireNotEmpty(seenKeys);
        return anomalies;
    }

    private BuildingCheckLayerCollector collect(String page) {
        BuildingCheckLayerCollector buildings =
                new BuildingCheckLayerCollector(LAYER, City.BERLIN, SOURCE_ID, SOURCE_SRID, mapper::toSolarPotential);
        parser.parse(page).forEach(buildings::add);
        return buildings;
    }

    /** The collector finds a key that occurs twice in a page; this finds one that occurs on two pages. */
    private static void requireNewKeys(Set<String> seenKeys, Set<String> pageKeys) {
        for (String key : pageKeys) {
            if (!seenKeys.add(key)) {
                throw new HeatSupplySourceException(
                        "area key " + key + " occurs on more than one page of layer " + LAYER);
            }
        }
    }

    private static void requireNotEmpty(Set<String> seenKeys) {
        if (seenKeys.isEmpty()) {
            throw new HeatSupplySourceException("layer " + LAYER + " is empty");
        }
    }
}
