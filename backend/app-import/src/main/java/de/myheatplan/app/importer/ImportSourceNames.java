package de.myheatplan.app.importer;

import java.util.List;

/** Names of the sources an import run can import; they are the values of {@code --source=<name>} (#51, #57). */
public final class ImportSourceNames {

    /** Name of the Berlin source. */
    static final String BERLIN = "berlin";

    /** Name of the Berlin address source (#69). */
    static final String BERLIN_ADDRESSES = "berlin-addresses";

    /** Name of the Berlin building type and age source (#103). */
    static final String BERLIN_BUILDINGS = "berlin-buildings";

    /** Name of the Berlin geothermal permission source (#113). */
    static final String BERLIN_GEOTHERMAL_PERMISSION = "berlin-geothermal-permission";

    /** Name of the Berlin ground-source yield source (#144). */
    static final String BERLIN_GROUND_SOURCE_YIELD = "berlin-ground-source-yield";

    /** Name of the Berlin solar potential source (#146). */
    static final String BERLIN_SOLAR_POTENTIAL = "berlin-solar-potential";

    /** Name of the Hamburg source. */
    static final String HAMBURG = "hamburg";

    /** Name of the Hamburg address source (#70). */
    static final String HAMBURG_ADDRESSES = "hamburg-addresses";

    /** Name of the Hamburg heat pump potential source (#102). */
    static final String HAMBURG_HEAT_PUMP_POTENTIAL = "hamburg-heat-pump-potential";

    /** Name of the Hamburg heating mix source (#110). */
    static final String HAMBURG_HEATING_MIX = "hamburg-heating-mix";

    /** Name of the Hamburg solar potential source (#159). */
    static final String HAMBURG_SOLAR_POTENTIAL = "hamburg-solar-potential";

    /** All known source names in ascending order. */
    public static final List<String> ALL = List.of(
            BERLIN,
            BERLIN_ADDRESSES,
            BERLIN_BUILDINGS,
            BERLIN_GEOTHERMAL_PERMISSION,
            BERLIN_GROUND_SOURCE_YIELD,
            BERLIN_SOLAR_POTENTIAL,
            HAMBURG,
            HAMBURG_ADDRESSES,
            HAMBURG_HEAT_PUMP_POTENTIAL,
            HAMBURG_HEATING_MIX,
            HAMBURG_SOLAR_POTENTIAL);

    private ImportSourceNames() {}
}
