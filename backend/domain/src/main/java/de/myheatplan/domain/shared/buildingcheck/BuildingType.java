package de.myheatplan.domain.shared.buildingcheck;

import java.util.Objects;
import java.util.Optional;

/**
 * Predominant building type of an area.
 *
 * @param category the building type; empty if the source gives no usable value, which is not the same as {@link
 *     BuildingTypeCategory#UNKNOWN}
 */
public record BuildingType(Optional<BuildingTypeCategory> category) implements BuildingCheckFact {

    public BuildingType {
        Objects.requireNonNull(category, "category must not be null");
    }

    @Override
    public BuildingCheckKind kind() {
        return BuildingCheckKind.BUILDING_TYPE;
    }

    @Override
    public boolean hasValue() {
        return category.isPresent();
    }
}
