package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.myheatplan.adapters.importing.wfs.WfsAttributeReading;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Maps the German attributes of a building of the Berlin solar layer to a {@link SolarPotential} (R-039). A value that
 * is missing or unusable is reported and never guessed.
 */
public final class BerlinSolarPotentialValueMapper {

    private static final String SUITABLE_AREA = "geeignete_flaeche";
    private static final String MODULE_COUNT = "anzahl_standardmodule";
    private static final String PEAK_POWER = "potenzielle_leistung";
    private static final String MONUMENT = "ist_denkmal";
    private static final String CALCULATOR_LINK = "solarrechner_link";

    /** Source attributes the mapper reads. */
    static final List<String> ATTRIBUTES = List.of(SUITABLE_AREA, MODULE_COUNT, PEAK_POWER, MONUMENT, CALCULATOR_LINK);

    /** Integers without a sign; the limit of the digits keeps the values in the range of int. */
    private static final Pattern INTEGER = Pattern.compile("\\d{1,9}");

    private static final String CALCULATOR_HOST = "solarrechner.berlin.de";

    /**
     * Reads the solar potential of the given building with one anomaly for each unusable attribute, in the order area,
     * modules, power, monument, link. The capacity needs all three numbers, although the module count is only checked.
     */
    public FactReading toSolarPotential(WfsFeature feature) {
        WfsAttributeReading<Double> suitableArea = WfsAttributeReading.ofDecimal(feature, SUITABLE_AREA);
        WfsAttributeReading<Integer> moduleCount =
                WfsAttributeReading.of(feature, MODULE_COUNT, BerlinSolarPotentialValueMapper::parseInteger);
        WfsAttributeReading<Double> peakPower = WfsAttributeReading.ofDecimal(feature, PEAK_POWER);
        WfsAttributeReading<Boolean> monument =
                WfsAttributeReading.of(feature, MONUMENT, BerlinSolarPotentialValueMapper::parseFlag);
        WfsAttributeReading<URI> calculatorUrl =
                WfsAttributeReading.ofHttpsLink(feature, CALCULATOR_LINK, CALCULATOR_HOST);
        Optional<SolarCapacity> capacity =
                moduleCount.value().isPresent() && suitableArea.value().isPresent()
                        ? peakPower.value().map(power -> new SolarCapacity(power, suitableArea.value()))
                        : Optional.empty();
        List<SourceAnomaly> anomalies = Stream.of(suitableArea, moduleCount, peakPower, monument, calculatorUrl)
                .flatMap(reading -> reading.anomaly().stream())
                .toList();
        return new FactReading(
                new SolarPotential(capacity, monument.value(), calculatorUrl.value(), Optional.empty()), anomalies);
    }

    private static Optional<Integer> parseInteger(String value) {
        return INTEGER.matcher(value).matches() ? Optional.of(Integer.valueOf(value)) : Optional.empty();
    }

    private static Optional<Boolean> parseFlag(String value) {
        return switch (value) {
            case "true" -> Optional.of(true);
            case "false" -> Optional.of(false);
            default -> Optional.empty();
        };
    }
}
