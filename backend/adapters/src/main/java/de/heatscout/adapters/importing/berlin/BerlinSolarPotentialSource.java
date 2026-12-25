package de.heatscout.adapters.importing.berlin;

import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.usecases.importing.BuildingCheckSource;
import de.heatscout.usecases.importing.DataSet;
import de.heatscout.usecases.importing.ImportedBuildingCheckArea;
import de.heatscout.usecases.importing.SourceAnomaly;
import de.heatscout.usecases.importing.SourceDescription;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** STUB for #146: reads the solar potential of every Berlin building (DS-BER-04), one batch per page. */
public final class BerlinSolarPotentialSource implements BuildingCheckSource {

    public static final String SOURCE_ID = "STUB";

    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID, DataSet.SOLAR_POTENTIAL, BerlinAddressSource.DESCRIPTION.license(), Optional.empty());

    public static final String SOURCE_NAMESPACE = "STUB";

    public static final String AREA_KEY = "STUB";

    public static final String GEOMETRY = "STUB";

    public static final int SOURCE_SRID = 0;

    public BerlinSolarPotentialSource(
            BerlinWfsClient client, WfsFeatureParser parser, BerlinSolarPotentialValueMapper mapper) {}

    @Override
    public List<SourceAnomaly> read(Consumer<List<ImportedBuildingCheckArea>> batchConsumer) {
        throw new UnsupportedOperationException("stub for #146");
    }
}
