package de.heatscout.adapters.importing.hamburg;

import de.heatscout.adapters.importing.wfs.BuildingCheckLayerCollector;
import de.heatscout.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.heatscout.adapters.importing.wfs.WfsFeature;
import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.domain.shared.License;
import de.heatscout.domain.shared.buildingcheck.HeatingMix;
import de.heatscout.domain.shared.buildingcheck.HeatingShares;
import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.usecases.importing.BuildingCheckSource;
import de.heatscout.usecases.importing.DataSet;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import de.heatscout.usecases.importing.ImportedBuildingCheckArea;
import de.heatscout.usecases.importing.SourceAnomaly;
import de.heatscout.usecases.importing.SourceDescription;
import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Reads how the buildings of Hamburg are heated today from the WFS of the current heat supply (DS-HH-01, US-304). Each
 * area unit ({@code gebietseinheit}) becomes one area with its five shares, or without any if they are not usable
 * together (ADR-0015).
 */
public final class HamburgHeatingMixSource implements BuildingCheckSource {

    /** Id of the source in docs/data-sources.md. */
    public static final String SOURCE_ID = "DS-HH-01";

    /**
     * Data set, license and attribution of the source as documented in docs/data-sources.md (US-105). The license
     * requires no attribution; the source is named voluntarily (Q-008).
     */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.HEATING_MIX,
            new License(
                    "dl-de/zero-2-0",
                    "Datenlizenz Deutschland – Zero – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/zero-2-0")),
            Optional.of("Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft"
                    + " / Aktuelle Wärmeversorgung - kommunale Wärmeplanung Hamburg"));

    /** Namespace of the feature elements of the source. */
    public static final String SOURCE_NAMESPACE = "https://registry.gdi-de.org/id/de.hh.up";

    /** Source attribute that identifies an area unit. */
    public static final String AREA_KEY = "gebietseinheit";

    /** Source attribute of the geometry. */
    public static final String GEOMETRY = "geom";

    /** EPSG code of the source geometries. */
    public static final int SOURCE_SRID = 25832;

    private static final String LAYER = "aktuelle_waermeversorgung_kwp";
    private static final String PREFIX = "de.hh.up:";

    /** Layer of the current heat supply. */
    public static final String TYPE_NAME = PREFIX + LAYER;

    private static final String HEAT_NETWORK = "waermenetzgebundene_gebaeude";
    private static final String ELECTRIC = "gebaeude_waermeversorgung_elektrisch";
    private static final String BIOGENIC = "gebaeude_waermeversorgung_biogen";
    private static final String FOSSIL = "gebaeude_waermeversorgung_fossil";
    private static final String UNKNOWN = "gebaeude_waermeversorgung_unbekannt";

    /** In the order in which the shares are checked. */
    private static final List<String> SHARES = List.of(HEAT_NETWORK, ELECTRIC, BIOGENIC, FOSSIL, UNKNOWN);

    /** Properties to request; the others are not needed and would double the size of the response. */
    public static final List<String> PROPERTY_NAMES = Stream.of(
                    Stream.of(AREA_KEY), SHARES.stream(), Stream.of(GEOMETRY))
            .flatMap(names -> names)
            .map(PREFIX::concat)
            .toList();

    private static final String SUM_FIELD = "sum of building shares";

    private final HamburgLayerReader layerReader;
    private final ShareSumTolerance tolerance;

    /**
     * Creates the source.
     *
     * @param client client of the layer {@link #TYPE_NAME} with the properties {@link #PROPERTY_NAMES}
     * @param parser parser for the features of the layer
     * @param tolerance how far the sum of the shares of an area may be from 100 percent
     */
    public HamburgHeatingMixSource(HamburgWfsClient client, WfsFeatureParser parser, ShareSumTolerance tolerance) {
        this.layerReader = new HamburgLayerReader(client, parser);
        this.tolerance = Objects.requireNonNull(tolerance, "tolerance must not be null");
    }

    /**
     * Reads the layer completely and hands its areas over as one batch, sorted by area key. An area without any share
     * and one whose shares are all 0 have no information. The same applies to unusable shares, which are reported with
     * at most one anomaly per area: the first value that is no integer from 0 to 100, otherwise the first missing share
     * or a sum outside the tolerance. An invalid geometry is reported as well.
     *
     * @throws HeatSupplySourceException if the layer cannot be read or is empty, the number of its features differs
     *     from the announced count, an area key occurs twice or an area has no geometry
     */
    @Override
    public List<SourceAnomaly> read(Consumer<List<ImportedBuildingCheckArea>> batchConsumer) {
        BuildingCheckLayerCollector collector =
                new BuildingCheckLayerCollector(LAYER, City.HAMBURG, SOURCE_ID, SOURCE_SRID, this::readFact);
        layerReader.readInto(LAYER, collector);
        batchConsumer.accept(collector.areas());
        return collector.anomalies();
    }

    private FactReading readFact(WfsFeature feature) {
        if (SHARES.stream().allMatch(attribute -> feature.value(attribute).isEmpty())) {
            return withoutShares(Optional.empty());
        }
        Optional<SourceAnomaly> anomaly = firstUnusableShare(feature).or(() -> firstMissingShare(feature));
        return anomaly.isPresent() ? withoutShares(anomaly) : readCompleteShares(feature);
    }

    private FactReading readCompleteShares(WfsFeature feature) {
        int sum =
                SHARES.stream().mapToInt(attribute -> share(feature, attribute)).sum();
        if (sum == 0) {
            return withoutShares(Optional.empty());
        }
        return tolerance.accepts(sum)
                ? new FactReading(new HeatingMix(Optional.of(toShares(feature))), Optional.empty())
                : withoutShares(Optional.of(new SourceAnomaly(feature.areaKey(), SUM_FIELD, String.valueOf(sum))));
    }

    private static HeatingShares toShares(WfsFeature feature) {
        return new HeatingShares(
                share(feature, HEAT_NETWORK),
                share(feature, ELECTRIC),
                share(feature, BIOGENIC),
                share(feature, FOSSIL),
                share(feature, UNKNOWN));
    }

    private static FactReading withoutShares(Optional<SourceAnomaly> anomaly) {
        return new FactReading(new HeatingMix(Optional.empty()), anomaly);
    }

    private static Optional<SourceAnomaly> firstUnusableShare(WfsFeature feature) {
        return SHARES.stream()
                .flatMap(attribute -> feature
                        .value(attribute)
                        .filter(value -> BuildingSharePercent.parse(value).isEmpty())
                        .map(unusable -> new SourceAnomaly(feature.areaKey(), attribute, unusable))
                        .stream())
                .findFirst();
    }

    private static Optional<SourceAnomaly> firstMissingShare(WfsFeature feature) {
        return SHARES.stream()
                .filter(attribute -> feature.value(attribute).isEmpty())
                .findFirst()
                .map(attribute -> new SourceAnomaly(feature.areaKey(), attribute, SourceAnomaly.MISSING));
    }

    /** Only for shares that are present and usable. */
    private static int share(WfsFeature feature, String attribute) {
        return BuildingSharePercent.parse(feature.value(attribute).orElseThrow())
                .orElseThrow();
    }
}
