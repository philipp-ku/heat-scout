package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector;
import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYield;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYieldClass;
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

/**
 * Reads from the WFS {@code ua_geothermisches_potenzial} (DS-BER-05) how much heat the ground gives to boreholes of
 * 100 m at 2,400 operating hours per year (US-307). The areas have their own boundaries and no block key, so their key
 * is the technical {@code id} (ADR-0015).
 */
public final class BerlinGroundSourceYieldSource implements BuildingCheckSource {

    /** Id of the source in docs/data-sources.md. */
    public static final String SOURCE_ID = "DS-BER-05";

    /**
     * Data set, license and attribution of the source as documented in docs/data-sources.md (US-105). The license is
     * the one of the address points and requires no attribution; the source is named voluntarily (Q-008).
     */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.GROUND_SOURCE_YIELD,
            BerlinAddressSource.DESCRIPTION.license(),
            Optional.of("Geoportal Berlin / Geothermisches Potenzial (Umweltatlas)"));

    /** Namespace of the feature elements of the source. */
    public static final String SOURCE_NAMESPACE = "ua_geothermisches_potenzial";

    /** Source attribute that identifies an area. */
    public static final String AREA_KEY = "id";

    /** Source attribute of the geometry. */
    public static final String GEOMETRY = "geom";

    /** EPSG code of the source geometries. */
    public static final int SOURCE_SRID = 25833;

    private static final String LAYER = "lb_geopot_2400100_fl";
    private static final String TYPE_NAME = SOURCE_NAMESPACE + ":" + LAYER;
    private static final String YIELD = "entzug";

    /** Depth and operating hours the layer is calculated for; they are part of its name, not of its attributes. */
    private static final int BOREHOLE_DEPTH_METRES = 100;

    private static final int OPERATING_HOURS_PER_YEAR = 2400;

    private final BerlinWfsClient client;
    private final WfsFeatureParser parser;
    private final BerlinGroundSourceYieldValueMapper mapper;

    /**
     * Creates the source.
     *
     * @param client client of the WFS, sorted by {@link #AREA_KEY}
     * @param parser parser for the features of the layer
     * @param mapper mapper of the source values
     */
    public BerlinGroundSourceYieldSource(
            BerlinWfsClient client, WfsFeatureParser parser, BerlinGroundSourceYieldValueMapper mapper) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        this.mapper = Objects.requireNonNull(mapper, "mapper must not be null");
    }

    /**
     * Reads the layer completely, sorted by area key, and hands its areas over as one batch. An absent value and one
     * that is not listed are reported as anomaly, like an invalid geometry; the area is then stored without a class.
     * Water is a listed value without a class and is not reported.
     *
     * @throws HeatSupplySourceException if the layer cannot be read completely or is empty, an area key occurs twice
     *     or an area has no geometry
     */
    @Override
    public List<SourceAnomaly> read(Consumer<List<ImportedBuildingCheckArea>> batchConsumer) {
        BuildingCheckLayerCollector collector =
                new BuildingCheckLayerCollector(LAYER, City.BERLIN, SOURCE_ID, SOURCE_SRID, this::readFact);
        client.fetchPages(
                TYPE_NAME,
                List.of(AREA_KEY, YIELD, GEOMETRY),
                page -> parser.parse(page).forEach(collector::add));
        collector.requireNotEmpty();
        batchConsumer.accept(collector.areas());
        return collector.anomalies();
    }

    private FactReading readFact(WfsFeature feature) {
        Optional<String> sourceValue = feature.value(YIELD);
        Optional<GroundSourceYieldClass> yieldClass = sourceValue.flatMap(mapper::toYieldClass);
        boolean known =
                yieldClass.isPresent() || sourceValue.filter(mapper::isWater).isPresent();
        Optional<SourceAnomaly> anomaly = known
                ? Optional.empty()
                : Optional.of(new SourceAnomaly(feature.areaKey(), YIELD, sourceValue.orElse(SourceAnomaly.MISSING)));
        return new FactReading(
                new GroundSourceYield(yieldClass, BOREHOLE_DEPTH_METRES, OPERATING_HOURS_PER_YEAR), anomaly);
    }
}
