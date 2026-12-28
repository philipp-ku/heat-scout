package de.myheatplan.domain.shared.buildingcheck;

import java.util.Objects;
import java.util.Optional;

/**
 * Predominant building age of an area.
 *
 * @param ageClass the age class; empty if the source gives no usable value
 */
public record BuildingAge(Optional<BuildingAgeClass> ageClass) implements BuildingCheckFact {

    public BuildingAge {
        Objects.requireNonNull(ageClass, "ageClass must not be null");
    }

    @Override
    public BuildingCheckKind kind() {
        return BuildingCheckKind.BUILDING_AGE;
    }

    @Override
    public boolean hasValue() {
        return ageClass.isPresent();
    }
}
