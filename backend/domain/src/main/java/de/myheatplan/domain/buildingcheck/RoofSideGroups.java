package de.myheatplan.domain.buildingcheck;

import static java.util.stream.Collectors.groupingBy;

import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.DoubleStream;

/** Groups the roof sides of a building by the direction they face (US-308, ADR-0017). */
public final class RoofSideGroups {

    private static final Comparator<Map.Entry<Optional<CompassDirection>, List<RoofSide>>> LARGEST_POWER_FIRST =
            Comparator.comparingDouble(group -> -powerOf(group.getValue()));
    private static final Comparator<Map.Entry<Optional<CompassDirection>, List<RoofSide>>> CLOCKWISE_THEN_FLAT =
            Comparator.comparingInt(group -> group.getKey().map(Enum::ordinal).orElse(Integer.MAX_VALUE));

    private RoofSideGroups() {}

    /**
     * Returns one group per direction and one for the flat sides, the largest power first. Groups with equal power go
     * clockwise from north, the flat one last.
     *
     * @param sides the roof sides of one building
     * @param city the city of the building, whose best placed roof side the rating compares with
     */
    public static List<RoofSideGroup> of(List<RoofSide> sides, City city) {
        double totalPower = powerOf(sides);
        return sides.stream().collect(groupingBy(RoofSideGroups::directionOf)).entrySet().stream()
                .sorted(LARGEST_POWER_FIRST.thenComparing(CLOCKWISE_THEN_FLAT))
                .map(group -> toGroup(group.getKey(), group.getValue(), totalPower, city))
                .toList();
    }

    private static Optional<CompassDirection> directionOf(RoofSide side) {
        return side.directionDegrees().map(CompassDirection::of);
    }

    private static RoofSideGroup toGroup(
            Optional<CompassDirection> direction, List<RoofSide> sides, double totalPower, City city) {
        return new RoofSideGroup(
                direction,
                (int) Math.round(slopesOf(sides).min().orElseThrow()),
                (int) Math.round(slopesOf(sides).max().orElseThrow()),
                sharePercent(powerOf(sides), totalPower),
                direction.flatMap(pitched -> RoofRating.of(YearlySolarYield.perKilowatt(sides), city)));
    }

    /** A share below 1 percent is not rounded up, so that 0 always means less than 1 percent. */
    private static int sharePercent(double power, double totalPower) {
        double percent = 100 * power / totalPower;
        return percent < 1 ? 0 : (int) Math.round(percent);
    }

    private static double powerOf(List<RoofSide> sides) {
        return sides.stream().mapToDouble(RoofSide::peakPowerKilowatts).sum();
    }

    private static DoubleStream slopesOf(List<RoofSide> sides) {
        return sides.stream().mapToDouble(RoofSide::slopeDegrees);
    }
}
