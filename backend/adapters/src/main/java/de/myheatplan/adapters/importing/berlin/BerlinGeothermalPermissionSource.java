package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector;
import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermission;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermissionType;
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
 * Reads from the WFS {@code geologie_rupelton} (DS-BER-03) where the Berlin water authority permits geothermal use and
 * with which measures (US-305). The areas have their own boundaries and no block key, so their key is the technical
 * {@code id} (ADR-0015).
 */
public final class BerlinGeothermalPermissionSource implements BuildingCheckSource {

    /** Id of the source in docs/data-sources.md. */
    public static final String SOURCE_ID = "DS-BER-03";

    /**
     * Data set, license and attribution of the source as documented in docs/data-sources.md (US-105). The license is
     * the one of the address points and requires no attribution; the source is named voluntarily (Q-008).
     */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.GEOTHERMAL_PERMISSION,
            BerlinAddressSource.DESCRIPTION.license(),
            Optional.of("Geoportal Berlin / Bohrtiefen der oberflächennahen Geothermie und Informationen zum"
                    + " wasserbehördlichen Vollzug"));

    /** Namespace of the feature elements of the source. */
    public static final String SOURCE_NAMESPACE = "geologie_rupelton";

    /** Source attribute that identifies an area. */
    public static final String AREA_KEY = "id";

    /** Source attribute of the geometry. */
    public static final String GEOMETRY = "geom";

    /** EPSG code of the source geometries. */
    public static final int SOURCE_SRID = 25833;

    private static final String LAYER = "b_geologie_rupelton_fl";
    private static final String TYPE_NAME = SOURCE_NAMESPACE + ":" + LAYER;
    private static final String PERMISSION_TYPE = "typ";

    private final BerlinWfsClient client;
    private final WfsFeatureParser parser;
    private final BerlinGeothermalPermissionValueMapper mapper;

    /**
     * Creates the source.
     *
     * @param client client of the WFS, sorted by {@link #AREA_KEY}
     * @param parser parser for the features of the layer
     * @param mapper mapper of the source values
     */
    public BerlinGeothermalPermissionSource(
            BerlinWfsClient client, WfsFeatureParser parser, BerlinGeothermalPermissionValueMapper mapper) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        this.mapper = Objects.requireNonNull(mapper, "mapper must not be null");
    }

    /**
     * Reads the layer completely, sorted by area key, and hands its areas over as one batch. Every area of the source has a value, so an absent one is
     * reported as anomaly, like a value that is not listed and an invalid geometry; the area is then stored without
     * a value.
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
                List.of(AREA_KEY, PERMISSION_TYPE, GEOMETRY),
                page -> parser.parse(page).forEach(collector::add));
        collector.requireNotEmpty();
        batchConsumer.accept(collector.areas());
        return collector.anomalies();
    }

    private FactReading readFact(WfsFeature feature) {
        Optional<String> sourceValue = feature.value(PERMISSION_TYPE);
        Optional<GeothermalPermissionType> type = sourceValue.flatMap(mapper::toPermissionType);
        Optional<SourceAnomaly> anomaly = type.isPresent()
                ? Optional.empty()
                : Optional.of(new SourceAnomaly(
                        feature.areaKey(), PERMISSION_TYPE, sourceValue.orElse(SourceAnomaly.MISSING)));
        return new FactReading(new GeothermalPermission(type), anomaly);
    }
}
