package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.hamburg.HamburgRoofSides.RoofSidesByBuilding;
import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.myheatplan.adapters.importing.wfs.WfsAreaGeometry;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckArea;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.usecases.importing.BuildingCheckSource;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedBuildingCheckArea;
import de.myheatplan.usecases.importing.SourceAnomaly;
import de.myheatplan.usecases.importing.SourceDescription;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Reads the solar potential of every Hamburg building (DS-HH-06) and hands the buildings over in batches while
 * the response is parsed (US-306, ADR-0015). The sides of their roofs come from a second layer, which is read first
 * (US-308, ADR-0017). Each layer is read with one GetFeature request. Only the values of the suitable roof sides and
 * the keys and anomalies of the earlier batches are kept in memory, never their areas.
 */
public final class HamburgSolarPotentialSource implements BuildingCheckSource {

    /** Id of the Hamburg solar potential source in docs/data-sources.md. */
    public static final String SOURCE_ID = "DS-HH-06";

    /** Data set, license and attribution of the source as documented in docs/data-sources.md (US-105). */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.SOLAR_POTENTIAL,
            new License(
                    "dl-de/by-2-0",
                    "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/by-2-0")),
            Optional.of("Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)"));

    /** Namespace of the feature elements of the source. */
    public static final String SOURCE_NAMESPACE = "https://registry.gdi-de.org/id/de.hh.up";

    /** Source attribute that identifies a building. */
    public static final String AREA_KEY = "buildingid";

    /** Source attribute of the geometry. */
    public static final String GEOMETRY = "geom";

    /** EPSG code of the source geometries. */
    public static final int SOURCE_SRID = 25832;

    /** Layer of the buildings. */
    public static final String TYPE_NAME = "de.hh.up:gebaeude";

    /** Properties requested from the layer. */
    public static final List<String> PROPERTY_NAMES = List.of(
            "de.hh.up:" + AREA_KEY,
            "de.hh.up:eignung",
            "de.hh.up:power",
            "de.hh.up:pvarea",
            "de.hh.up:calcurl_pv",
            "de.hh.up:" + GEOMETRY);

    private static final String LAYER = "gebaeude";

    private final HamburgWfsClient client;
    private final WfsFeatureParser parser;
    private final HamburgSolarPotentialValueMapper mapper;
    private final int batchSize;
    private final HamburgRoofSides roofSides;

    /**
     * Creates the source.
     *
     * @param client client of the layer {@link #TYPE_NAME} with the {@link #PROPERTY_NAMES}
     * @param parser parser for the features of the layer
     * @param mapper mapper of the source values
     * @param batchSize largest number of buildings per batch, strictly positive
     * @param roofSides reader of the roof sides of the buildings
     */
    public HamburgSolarPotentialSource(
            HamburgWfsClient client,
            WfsFeatureParser parser,
            HamburgSolarPotentialValueMapper mapper,
            int batchSize,
            HamburgRoofSides roofSides) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        this.mapper = Objects.requireNonNull(mapper, "mapper must not be null");
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize must be positive but was " + batchSize);
        }
        this.batchSize = batchSize;
        this.roofSides = Objects.requireNonNull(roofSides, "roofSides must not be null");
    }

    /**
     * Reads all buildings in the order of the response; the last batch holds the rest and no batch is empty. An
     * unusable value is treated as missing and reported as anomaly, like an invalid geometry. The source repeats a few
     * building ids with different polygons (R-041): the second polygon gets the key {@code <id>-2}, and the id is
     * reported. Both polygons get the roof sides of the id. A building without a power above 0 has no roof sides, even
     * if the source delivers some.
     *
     * @return the anomalies of the roof sides, followed by those of the buildings
     * @throws HeatSupplySourceException if one of the layers cannot be read or is empty, the number of its features
     *     differs from the hits count, or a building has no geometry
     */
    @Override
    public List<SourceAnomaly> read(Consumer<List<ImportedBuildingCheckArea>> batchConsumer) {
        BuildingBatches batches = new BuildingBatches(batchConsumer, roofSides.read());
        long announcedCount = client.fetchAll(in -> parser.parse(in, batches::add));
        HamburgLayerReader.requireComplete(LAYER, batches.buildingCount(), announcedCount);
        batches.flush();
        return batches.anomalies();
    }

    /** Collects the areas of the parsed buildings into batches, and the anomalies of all buildings. */
    private final class BuildingBatches {

        private final Consumer<List<ImportedBuildingCheckArea>> batchConsumer;
        private final RoofSidesByBuilding sidesByBuilding;
        private final Set<String> storedKeys = new HashSet<>();
        private final List<SourceAnomaly> anomalies;
        private List<ImportedBuildingCheckArea> batch = new ArrayList<>();

        BuildingBatches(Consumer<List<ImportedBuildingCheckArea>> batchConsumer, RoofSidesByBuilding sidesByBuilding) {
            this.batchConsumer = batchConsumer;
            this.sidesByBuilding = sidesByBuilding;
            this.anomalies = new ArrayList<>(sidesByBuilding.anomalies());
        }

        void add(WfsFeature delivered) {
            WfsFeature building = withUniqueKey(delivered);
            FactReading reading = mapper.toSolarPotential(building);
            SolarPotential potential = withRoofSides((SolarPotential) reading.fact(), delivered.areaKey());
            WfsAreaGeometry geometry = WfsAreaGeometry.of(building, SOURCE_SRID);
            anomalies.addAll(reading.anomalies());
            geometry.anomaly().ifPresent(anomalies::add);
            batch.add(new ImportedBuildingCheckArea(
                    new BuildingCheckArea(City.HAMBURG, new SourceReference(SOURCE_ID, building.areaKey()), potential),
                    geometry.areaGeometry()));
            if (batch.size() == batchSize) {
                flush();
            }
        }

        void flush() {
            if (!batch.isEmpty()) {
                List<ImportedBuildingCheckArea> full = batch;
                batch = new ArrayList<>();
                batchConsumer.accept(full);
            }
        }

        /** Every building has a stored key of its own, so this counts repeated ids as well. */
        int buildingCount() {
            return storedKeys.size();
        }

        List<SourceAnomaly> anomalies() {
            return anomalies;
        }

        /** The source delivers suitable sides for some buildings without a power; they are left out on purpose. */
        private SolarPotential withRoofSides(SolarPotential potential, String buildingId) {
            return potential
                            .capacity()
                            .filter(SolarCapacity::hasSuitableRoofArea)
                            .isPresent()
                    ? potential.withRoofSides(sidesByBuilding.of(buildingId))
                    : potential;
        }

        private WfsFeature withUniqueKey(WfsFeature building) {
            String id = building.areaKey();
            if (storedKeys.add(id)) {
                return building;
            }
            String key = nextFreeKey(id);
            anomalies.add(new SourceAnomaly(key, AREA_KEY, id));
            return new WfsFeature(key, building.values(), building.geometry());
        }

        private String nextFreeKey(String id) {
            int number = 2;
            while (!storedKeys.add(id + "-" + number)) {
                number++;
            }
            return id + "-" + number;
        }
    }
}
