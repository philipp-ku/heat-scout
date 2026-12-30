package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.wfs.WfsAttributeReading;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Maps the German attributes of a roof side of the Hamburg solar potential to a {@link RoofSide} (ADR-0017). Only the
 * sides of the suitable classes have a part in the power of their building. A value that is missing or unusable is
 * reported and never guessed.
 */
public final class HamburgRoofSideMapper {

    private static final String POWER = "power";
    private static final String SLOPE = "slope";
    private static final String DIRECTION = "aspect";
    private static final String MOUNTING_FRAME = "aufstd";
    private static final String YIELD = "ertkwp_k";
    private static final String YIELD_WITH_FRAME = "ertkwp_ka";

    private static final double VERTICAL_DEGREES = 90;
    private static final double FULL_CIRCLE_DEGREES = 360;

    /**
     * Reads the given roof side with one anomaly for each unusable attribute, in the order class, power, slope,
     * direction, mounting frame, yield. Attributes that have no meaning for the side are not read: all of them if its
     * class is unknown or not suitable, the direction unless the side is known to be pitched, and the yield that does
     * not apply.
     */
    public RoofSideReading toRoofSide(WfsFeature feature) {
        WfsAttributeReading<HamburgSolarPotentialValueMapper.Suitability> suitability =
                HamburgSolarPotentialValueMapper.readSuitability(feature);
        return suitability
                .value()
                .map(known -> switch (known) {
                    case SUITABLE -> suitableSide(feature);
                    case NOT_SUITABLE, NO_INFORMATION -> new RoofSideReading(Optional.empty(), List.of());
                })
                .orElseGet(() -> new RoofSideReading(
                        Optional.empty(), suitability.anomaly().stream().toList()));
    }

    private static RoofSideReading suitableSide(WfsFeature feature) {
        WfsAttributeReading<Double> power = readPositive(feature, POWER);
        WfsAttributeReading<Double> slope =
                WfsAttributeReading.ofDecimal(feature, SLOPE, degrees -> degrees <= VERTICAL_DEGREES);
        Optional<WfsAttributeReading<Double>> direction = slope.value()
                .filter(degrees -> degrees >= RoofSide.FLAT_BELOW_DEGREES)
                .map(pitched -> readDirection(feature));
        WfsAttributeReading<Boolean> frame =
                WfsAttributeReading.of(feature, MOUNTING_FRAME, HamburgRoofSideMapper::parseFrame);
        Optional<WfsAttributeReading<Double>> yieldPerKilowatt =
                frame.value().map(recommended -> readPositive(feature, recommended ? YIELD_WITH_FRAME : YIELD));

        List<SourceAnomaly> anomalies = Stream.of(
                        power.anomaly(),
                        slope.anomaly(),
                        direction.flatMap(WfsAttributeReading::anomaly),
                        frame.anomaly(),
                        yieldPerKilowatt.flatMap(WfsAttributeReading::anomaly))
                .flatMap(Optional::stream)
                .toList();
        if (!anomalies.isEmpty()) {
            return new RoofSideReading(Optional.empty(), anomalies);
        }
        RoofSide side = new RoofSide(
                power.value().orElseThrow(),
                yieldPerKilowatt.flatMap(WfsAttributeReading::value).orElseThrow(),
                slope.value().orElseThrow(),
                direction.flatMap(WfsAttributeReading::value));
        return new RoofSideReading(Optional.of(side), anomalies);
    }

    private static WfsAttributeReading<Double> readPositive(WfsFeature feature, String attribute) {
        return WfsAttributeReading.ofDecimal(feature, attribute, value -> value > 0);
    }

    /** The source uses both 0° and 360° for north. */
    private static WfsAttributeReading<Double> readDirection(WfsFeature feature) {
        WfsAttributeReading<Double> direction =
                WfsAttributeReading.ofDecimal(feature, DIRECTION, degrees -> degrees <= FULL_CIRCLE_DEGREES);
        return new WfsAttributeReading<>(
                direction.value().map(degrees -> degrees % FULL_CIRCLE_DEGREES), direction.anomaly());
    }

    /** Returns whether the city recommends a mounting frame. */
    private static Optional<Boolean> parseFrame(String value) {
        return switch (value) {
            case "0" -> Optional.of(false);
            case "1" -> Optional.of(true);
            default -> Optional.empty();
        };
    }

    /** The side, or the reasons why it is unusable; both are empty for a side that is not suitable. */
    public record RoofSideReading(Optional<RoofSide> side, List<SourceAnomaly> anomalies) {}
}
