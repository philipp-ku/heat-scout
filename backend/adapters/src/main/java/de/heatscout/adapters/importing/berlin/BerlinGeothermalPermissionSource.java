package de.heatscout.adapters.importing.berlin;

import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.usecases.importing.BuildingCheckReadResult;
import de.heatscout.usecases.importing.BuildingCheckSource;
import de.heatscout.usecases.importing.SourceDescription;

/** STUB of #113 so that the tests compile; only the agreed constants are real, the implementation is missing. */
public final class BerlinGeothermalPermissionSource implements BuildingCheckSource {

    public static final String SOURCE_ID = "DS-BER-03";
    public static final SourceDescription DESCRIPTION = null;
    public static final String SOURCE_NAMESPACE = "geologie_rupelton";
    public static final String AREA_KEY = "id";
    public static final String GEOMETRY = "geom";
    public static final int SOURCE_SRID = 25833;

    public BerlinGeothermalPermissionSource(
            BerlinWfsClient client, WfsFeatureParser parser, BerlinGeothermalPermissionValueMapper mapper) {}

    @Override
    public BuildingCheckReadResult read() {
        throw new UnsupportedOperationException("stub of #113");
    }
}
