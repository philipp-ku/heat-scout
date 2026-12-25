package de.heatscout.adapters.importing.hamburg;

import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.usecases.importing.BuildingCheckSource;
import de.heatscout.usecases.importing.ImportedBuildingCheckArea;
import de.heatscout.usecases.importing.SourceAnomaly;
import de.heatscout.usecases.importing.SourceDescription;
import java.util.List;
import java.util.function.Consumer;

/** STUB of #110: empty constants and no behaviour, so that the tests compile. */
public final class HamburgHeatingMixSource implements BuildingCheckSource {

    public static final String SOURCE_ID = "";
    public static final SourceDescription DESCRIPTION = null;
    public static final String SOURCE_NAMESPACE = "";
    public static final String TYPE_NAME = "";
    public static final String AREA_KEY = "";
    public static final String GEOMETRY = "";
    public static final int SOURCE_SRID = 0;
    public static final List<String> PROPERTY_NAMES = List.of();

    /** STUB of #110. */
    public HamburgHeatingMixSource(HamburgWfsClient client, WfsFeatureParser parser, ShareSumTolerance tolerance) {}

    @Override
    public List<SourceAnomaly> read(Consumer<List<ImportedBuildingCheckArea>> batchConsumer) {
        throw new UnsupportedOperationException("STUB of #110");
    }
}
