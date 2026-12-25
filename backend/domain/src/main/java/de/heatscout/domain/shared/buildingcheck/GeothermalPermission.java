package de.heatscout.domain.shared.buildingcheck;

import java.util.Optional;

/** STUB of #113 so that the tests compile; the implementation is missing. */
public record GeothermalPermission(Optional<GeothermalPermissionType> type) implements BuildingCheckFact {

    @Override
    public BuildingCheckKind kind() {
        throw new UnsupportedOperationException("stub of #113");
    }

    @Override
    public boolean hasValue() {
        throw new UnsupportedOperationException("stub of #113");
    }
}
