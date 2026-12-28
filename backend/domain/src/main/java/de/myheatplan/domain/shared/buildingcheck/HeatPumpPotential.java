package de.myheatplan.domain.shared.buildingcheck;

import java.util.Objects;
import java.util.OptionalInt;

/**
 * Share of the buildings of an area that could theoretically be heated with a heat pump of the given type.
 *
 * @param type type of the heat pump
 * @param buildingSharePercent share in whole percent (0 to 100); empty if the source gives no usable value, which
 *     is not the same as 0
 */
public record HeatPumpPotential(HeatPumpType type, OptionalInt buildingSharePercent) implements BuildingCheckFact {

    private static final int MAX_PERCENT = 100;

    public HeatPumpPotential {
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(buildingSharePercent, "buildingSharePercent must not be null");
        buildingSharePercent.ifPresent(HeatPumpPotential::requirePercent);
    }

    @Override
    public BuildingCheckKind kind() {
        return switch (type) {
            case GROUND_SOURCE -> BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE;
            case AIR_SOURCE -> BuildingCheckKind.HEAT_PUMP_AIR_SOURCE;
        };
    }

    @Override
    public boolean hasValue() {
        return buildingSharePercent.isPresent();
    }

    private static void requirePercent(int share) {
        if (share < 0 || share > MAX_PERCENT) {
            throw new IllegalArgumentException("buildingSharePercent must be from 0 to 100 but was " + share);
        }
    }
}
