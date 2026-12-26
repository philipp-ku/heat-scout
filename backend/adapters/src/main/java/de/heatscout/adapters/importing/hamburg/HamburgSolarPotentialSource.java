package de.heatscout.adapters.importing.hamburg;

import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.domain.shared.License;
import de.heatscout.usecases.importing.BuildingCheckSource;
import de.heatscout.usecases.importing.DataSet;
import de.heatscout.usecases.importing.ImportedBuildingCheckArea;
import de.heatscout.usecases.importing.SourceAnomaly;
import de.heatscout.usecases.importing.SourceDescription;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** Reads the solar potential of every Hamburg building (DS-HH-06). STUB for #159: only the constants are real. */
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

    /** STUB for #159: the arguments are neither checked nor kept. */
    public HamburgSolarPotentialSource(
            HamburgWfsClient client, WfsFeatureParser parser, HamburgSolarPotentialValueMapper mapper, int batchSize) {}

    /** STUB for #159. */
    @Override
    public List<SourceAnomaly> read(Consumer<List<ImportedBuildingCheckArea>> batchConsumer) {
        throw new UnsupportedOperationException("STUB for #159");
    }
}
