package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.myheatplan.adapters.importing.wfs.WfsAttributeReading;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarNote;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.function.DoublePredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Maps the German attributes of a building of the Hamburg solar layer to a {@link SolarPotential} (R-041). The class
 * in {@code eignung} decides which power is plausible. A value that is missing or unusable is reported and never
 * guessed. The source has no monument flag.
 */
public final class HamburgSolarPotentialValueMapper {

    private static final String SUITABILITY = "eignung";
    private static final String POWER = "power";
    private static final String AREA = "pvarea";
    private static final String CALCULATOR_LINK = "calcurl_pv";

    /** The number of the class, followed by its text. */
    private static final Pattern SUITABILITY_CLASS = Pattern.compile("Eignung (\\d)( .*)?");

    private static final String CALCULATOR_HOST = "hamburg.o.geoplex.de";

    /** Above it the area contradicts the power (R-041); an area of 0 contradicts every power. */
    private static final double MAX_KILOWATTS_PER_SQUARE_METRE = 0.25;

    /**
     * Reads the solar potential of the given building with one anomaly for each unusable attribute, in the order
     * class, power, area, link. Attributes that have no meaning for the class are not read.
     */
    public FactReading toSolarPotential(WfsFeature feature) {
        WfsAttributeReading<Suitability> suitability = readSuitability(feature);
        return suitability
                .value()
                .map(known -> switch (known) {
                    case SUITABLE -> suitableRoof(feature);
                    case NOT_SUITABLE -> noSuitableRoof(feature);
                    case NO_INFORMATION -> noInformation(feature);
                })
                .orElseGet(() -> withoutCapacity(suitability.anomaly()));
    }

    /** Reads the class, which the buildings and the roof sides of the source share. */
    static WfsAttributeReading<Suitability> readSuitability(WfsFeature feature) {
        return WfsAttributeReading.of(feature, SUITABILITY, HamburgSolarPotentialValueMapper::parseSuitability);
    }

    private static Optional<Suitability> parseSuitability(String value) {
        Matcher matcher = SUITABILITY_CLASS.matcher(value);
        return matcher.matches() ? suitabilityOf(matcher.group(1)) : Optional.empty();
    }

    private static Optional<Suitability> suitabilityOf(String classNumber) {
        return switch (classNumber) {
            case "1", "2", "3" -> Optional.of(Suitability.SUITABLE);
            case "6" -> Optional.of(Suitability.NOT_SUITABLE);
            case "0", "8" -> Optional.of(Suitability.NO_INFORMATION);
            default -> Optional.empty();
        };
    }

    private static FactReading suitableRoof(WfsFeature feature) {
        WfsAttributeReading<Double> power = readPower(feature, kilowatts -> kilowatts > 0);
        return power.value()
                .map(kilowatts -> withCapacity(
                        kilowatts,
                        AreaReading.of(feature, kilowatts),
                        Optional.of(WfsAttributeReading.ofHttpsLink(feature, CALCULATOR_LINK, CALCULATOR_HOST))))
                .orElseGet(() -> withoutCapacity(power.anomaly()));
    }

    /** Such a building has no link in the source. */
    private static FactReading noSuitableRoof(WfsFeature feature) {
        WfsAttributeReading<Double> power = readPower(feature, HamburgSolarPotentialValueMapper::isZero);
        return power.value()
                .map(kilowatts -> withCapacity(kilowatts, AreaReading.of(feature, kilowatts), Optional.empty()))
                .orElseGet(() -> withoutCapacity(power.anomaly()));
    }

    /** A missing power is normal here, but any other than 0 contradicts the class. */
    private static FactReading noInformation(WfsFeature feature) {
        return withoutCapacity(feature.value(POWER)
                .flatMap(delivered -> readPower(feature, HamburgSolarPotentialValueMapper::isZero)
                        .anomaly()));
    }

    private static WfsAttributeReading<Double> readPower(WfsFeature feature, DoublePredicate accepted) {
        return WfsAttributeReading.ofDecimal(feature, POWER, accepted);
    }

    private static boolean isZero(double kilowatts) {
        return kilowatts == 0;
    }

    private static FactReading withCapacity(
            double kilowatts, AreaReading area, Optional<WfsAttributeReading<URI>> calculatorUrl) {
        SolarPotential potential = new SolarPotential(
                Optional.of(new SolarCapacity(kilowatts, area.usable().value())),
                Optional.empty(),
                calculatorUrl.flatMap(WfsAttributeReading::value),
                area.note());
        List<SourceAnomaly> anomalies = Stream.of(
                        area.usable().anomaly(), calculatorUrl.flatMap(WfsAttributeReading::anomaly))
                .flatMap(Optional::stream)
                .toList();
        return new FactReading(potential, anomalies);
    }

    private static FactReading withoutCapacity(Optional<SourceAnomaly> anomaly) {
        return new FactReading(
                new SolarPotential(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty()), anomaly);
    }

    /** What the class says about a roof or one of its sides. */
    enum Suitability {
        SUITABLE,
        NOT_SUITABLE,
        NO_INFORMATION
    }

    /** The area of a building; a well-formed one that contradicts the power is left out with a note. */
    private record AreaReading(WfsAttributeReading<Double> usable, Optional<SolarNote> note) {

        static AreaReading of(WfsFeature feature, double kilowatts) {
            WfsAttributeReading<Double> delivered = WfsAttributeReading.ofDecimal(feature, AREA);
            WfsAttributeReading<Double> usable =
                    WfsAttributeReading.ofDecimal(feature, AREA, area -> !contradicts(area, kilowatts));
            boolean contradictory =
                    delivered.value().isPresent() && usable.value().isEmpty();
            return new AreaReading(
                    usable, contradictory ? Optional.of(SolarNote.AREA_CONTRADICTS_POWER) : Optional.empty());
        }

        private static boolean contradicts(double squareMetres, double kilowatts) {
            return kilowatts > squareMetres * MAX_KILOWATTS_PER_SQUARE_METRE;
        }
    }
}
