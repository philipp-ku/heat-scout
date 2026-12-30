package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.hamburg.HamburgRoofSideMapper.RoofSideReading;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Reads the roof sides of the Hamburg buildings (DS-HH-06) with one GetFeature request and without their geometry
 * (US-308, ADR-0017). Only the values of the suitable sides are kept in memory, never the features of the layer.
 */
public final class HamburgRoofSides {

    /** Layer of the roof sides. */
    public static final String TYPE_NAME = "de.hh.up:dachseiten";

    /** Properties requested from the layer. */
    public static final List<String> PROPERTY_NAMES = List.of(
            "de.hh.up:buildingid",
            "de.hh.up:eignung",
            "de.hh.up:power",
            "de.hh.up:aspect",
            "de.hh.up:slope",
            "de.hh.up:aufstd",
            "de.hh.up:ertkwp_k",
            "de.hh.up:ertkwp_ka");

    private static final String LAYER = "dachseiten";

    /** Puts a flat side before those with a direction. */
    private static final double BEFORE_ALL_DIRECTIONS = -1;

    /**
     * Highest power first, then highest yield, direction and slope, so that the order of the response does not matter.
     */
    private static final Comparator<RoofSide> ORDER = Comparator.comparingDouble(RoofSide::peakPowerKilowatts)
            .thenComparingDouble(RoofSide::yieldKilowattHoursPerKilowatt)
            .reversed()
            .thenComparingDouble(side -> side.directionDegrees().orElse(BEFORE_ALL_DIRECTIONS))
            .thenComparingDouble(RoofSide::slopeDegrees);

    private final HamburgWfsClient client;
    private final WfsFeatureParser parser;
    private final HamburgRoofSideMapper mapper;

    /**
     * Creates the reader.
     *
     * @param client client of the layer {@link #TYPE_NAME} with the {@link #PROPERTY_NAMES}
     * @param parser parser for the features of the layer, with the building id as key
     * @param mapper mapper of the source values
     */
    public HamburgRoofSides(HamburgWfsClient client, WfsFeatureParser parser, HamburgRoofSideMapper mapper) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        this.mapper = Objects.requireNonNull(mapper, "mapper must not be null");
    }

    /**
     * Reads the suitable sides of all buildings. A building with an unusable side gets no sides at all, because the
     * others would not make up its whole power.
     *
     * @throws HeatSupplySourceException if the layer cannot be read or is empty, or the number of its features differs
     *     from the hits count
     */
    public RoofSidesByBuilding read() {
        SideCollector collector = new SideCollector();
        long announcedCount = client.fetchAll(in -> parser.parse(in, collector::add));
        HamburgLayerReader.requireComplete(LAYER, collector.featureCount, announcedCount);
        return collector.toSidesByBuilding();
    }

    /** Collects the suitable sides by building while the features are read. */
    private final class SideCollector {

        private final Map<String, List<RoofSide>> sidesByBuilding = new HashMap<>();
        private final Set<String> buildingsWithUnusableSide = new HashSet<>();
        private final List<SourceAnomaly> anomalies = new ArrayList<>();
        private int featureCount;

        void add(WfsFeature feature) {
            featureCount++;
            String buildingId = feature.areaKey();
            RoofSideReading reading = mapper.toRoofSide(feature);
            if (!reading.anomalies().isEmpty()) {
                anomalies.addAll(reading.anomalies());
                buildingsWithUnusableSide.add(buildingId);
                sidesByBuilding.remove(buildingId);
            }
            if (!buildingsWithUnusableSide.contains(buildingId)) {
                reading.side()
                        .ifPresent(side -> sidesByBuilding
                                .computeIfAbsent(buildingId, id -> new ArrayList<>())
                                .add(side));
            }
        }

        RoofSidesByBuilding toSidesByBuilding() {
            sidesByBuilding.replaceAll(
                    (buildingId, sides) -> sides.stream().sorted(ORDER).toList());
            return new RoofSidesByBuilding(sidesByBuilding, anomalies);
        }
    }

    /** The suitable roof sides of all buildings. */
    public static final class RoofSidesByBuilding {

        private final Map<String, List<RoofSide>> sidesByBuilding;
        private final List<SourceAnomaly> anomalies;

        private RoofSidesByBuilding(Map<String, List<RoofSide>> sidesByBuilding, List<SourceAnomaly> anomalies) {
            this.sidesByBuilding = sidesByBuilding;
            this.anomalies = List.copyOf(anomalies);
        }

        /**
         * Returns the sides of the building, highest power first; empty if it has no suitable side or an unusable one.
         */
        public List<RoofSide> of(String buildingId) {
            return sidesByBuilding.getOrDefault(buildingId, List.of());
        }

        /** Returns the unusable values of all sides, in the order of the response. */
        public List<SourceAnomaly> anomalies() {
            return anomalies;
        }
    }
}
