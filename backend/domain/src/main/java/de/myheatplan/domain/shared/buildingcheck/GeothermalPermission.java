package de.myheatplan.domain.shared.buildingcheck;

import java.util.Objects;
import java.util.Optional;

/**
 * What the water authority says about geothermal use in an area.
 *
 * @param type the permission type; empty if the source gives no usable value, which is not the same as {@link
 *     GeothermalPermissionType#WATER}
 */
public record GeothermalPermission(Optional<GeothermalPermissionType> type) implements BuildingCheckFact {

    public GeothermalPermission {
        Objects.requireNonNull(type, "type must not be null");
    }

    @Override
    public BuildingCheckKind kind() {
        return BuildingCheckKind.GEOTHERMAL_PERMISSION;
    }

    @Override
    public boolean hasValue() {
        return type.isPresent();
    }
}
