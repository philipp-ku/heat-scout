package de.heatscout.adapters.importing.berlin;

import de.heatscout.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.heatscout.adapters.importing.wfs.WfsFeature;
import de.heatscout.domain.shared.buildingcheck.SolarCapacity;
import de.heatscout.domain.shared.buildingcheck.SolarPotential;
import de.heatscout.usecases.importing.SourceAnomaly;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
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

    /** Plain decimals without a sign; the limits of the digits keep the values finite and in the range of int. */
    private static final Pattern DECIMAL = Pattern.compile("\\d{1,15}(\\.\\d{1,15})?");

    private static final Pattern INTEGER = Pattern.compile("\\d{1,9}");

    private static final String CALCULATOR_SCHEME = "https";
    private static final String CALCULATOR_HOST = "solarrechner.berlin.de";

    /**
     * Reads the solar potential of the given building with one anomaly for each unusable attribute, in the order area,
     * modules, power, monument, link. The capacity needs all three numbers.
     */
    public FactReading toSolarPotential(WfsFeature feature) {
        AttributeReading<Double> suitableArea =
                read(feature, SUITABLE_AREA, BerlinSolarPotentialValueMapper::parseDecimal);
        AttributeReading<Integer> moduleCount =
                read(feature, MODULE_COUNT, BerlinSolarPotentialValueMapper::parseInteger);
        AttributeReading<Double> peakPower = read(feature, PEAK_POWER, BerlinSolarPotentialValueMapper::parseDecimal);
        AttributeReading<Boolean> monument = read(feature, MONUMENT, BerlinSolarPotentialValueMapper::parseFlag);
        AttributeReading<URI> calculatorUrl =
                read(feature, CALCULATOR_LINK, BerlinSolarPotentialValueMapper::parseCalculatorUrl);
        // STUB for #159: adapted to the new signatures only.
        Optional<SolarCapacity> capacity = suitableArea
                .value()
                .flatMap(area -> moduleCount
                        .value()
                        .flatMap(modules ->
                                peakPower.value().map(power -> new SolarCapacity(power, Optional.of(area)))));
        List<SourceAnomaly> anomalies = Stream.of(suitableArea, moduleCount, peakPower, monument, calculatorUrl)
                .flatMap(reading -> reading.anomaly().stream())
                .toList();
        return new FactReading(
                new SolarPotential(capacity, monument.value(), calculatorUrl.value(), Optional.empty()), anomalies);
    }

    private static <T> AttributeReading<T> read(
            WfsFeature feature, String attribute, Function<String, Optional<T>> parser) {
        Optional<String> sourceValue = feature.value(attribute);
        Optional<T> value = sourceValue.flatMap(parser);
        Optional<SourceAnomaly> anomaly = value.isPresent()
                ? Optional.empty()
                : Optional.of(
                        new SourceAnomaly(feature.areaKey(), attribute, sourceValue.orElse(SourceAnomaly.MISSING)));
        return new AttributeReading<>(value, anomaly);
    }

    private static Optional<Double> parseDecimal(String value) {
        return DECIMAL.matcher(value).matches() ? Optional.of(Double.valueOf(value)) : Optional.empty();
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

    /** The links of the source contain a space between the coordinates, which is not allowed in a URI. */
    private static Optional<URI> parseCalculatorUrl(String value) {
        try {
            return Optional.of(new URI(value.replace(" ", "%20")))
                    .filter(BerlinSolarPotentialValueMapper::isCalculatorUrl);
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    /** The authority equals the host only without user info and port. */
    private static boolean isCalculatorUrl(URI uri) {
        return CALCULATOR_SCHEME.equals(uri.getScheme()) && CALCULATOR_HOST.equals(uri.getRawAuthority());
    }

    /** Value of one attribute; without a usable value there is an anomaly instead. */
    private record AttributeReading<T>(Optional<T> value, Optional<SourceAnomaly> anomaly) {}
}
