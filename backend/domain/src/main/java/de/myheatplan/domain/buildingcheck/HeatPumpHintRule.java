package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import java.util.Objects;
import java.util.Optional;

/**
 * Rules B1 to B7 of the heat pump hint for Berlin (US-303, R-013). Assigning building types and ages to levels, the
 * boundary at 1979 and treating mixed ages as older are an own assumption of MyHeatPlan, not a statement of the source.
 */
public final class HeatPumpHintRule {

    private HeatPumpHintRule() {}

    /**
     * Returns the reason of the rule that applies to the predominant building type and age of an area.
     *
     * @param type the building type; empty if there is no information, which counts like an unknown type
     * @param age the age class; empty if there is no information
     */
    public static HeatPumpHintReason reasonFor(Optional<BuildingTypeCategory> type, Optional<BuildingAgeClass> age) {
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(age, "age must not be null");
        return type.map(category -> reasonForType(category, age)).orElse(HeatPumpHintReason.BUILDING_TYPE_UNKNOWN);
    }

    private static HeatPumpHintReason reasonForType(BuildingTypeCategory type, Optional<BuildingAgeClass> age) {
        return switch (type) {
            case DETACHED_HOUSE, TERRACED_HOUSE ->
                reasonForAge(age, HeatPumpHintReason.HOUSES_FROM_1979, HeatPumpHintReason.HOUSES_OLDER_OR_MIXED_AGE);
            case APARTMENT_BUILDING, LARGE_APARTMENT_BUILDING ->
                reasonForAge(
                        age, HeatPumpHintReason.APARTMENTS_FROM_1979, HeatPumpHintReason.APARTMENTS_OLDER_OR_MIXED_AGE);
            case NON_RESIDENTIAL_BUILDING -> HeatPumpHintReason.NON_RESIDENTIAL_BUILDINGS;
            case UNKNOWN -> HeatPumpHintReason.BUILDING_TYPE_UNKNOWN;
        };
    }

    private static HeatPumpHintReason reasonForAge(
            Optional<BuildingAgeClass> age, HeatPumpHintReason from1979, HeatPumpHintReason olderOrMixed) {
        return age.map(ageClass -> switch (ageClass) {
                    case BEFORE_1919, FROM_1919_TO_1948, FROM_1949_TO_1978, MIXED -> olderOrMixed;
                    case FROM_1979_TO_1990, FROM_1991_TO_2000, FROM_2001_TO_2010, FROM_2011_TO_2019, SINCE_2020 ->
                        from1979;
                    case NO_RESIDENTIAL_BUILDINGS -> HeatPumpHintReason.BUILDING_AGE_UNKNOWN;
                })
                .orElse(HeatPumpHintReason.BUILDING_AGE_UNKNOWN);
    }
}
