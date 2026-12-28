package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Result of a building check lookup (US-301, US-302, US-303, US-304, US-305, US-306, US-307).
 *
 * @param city city whose facts were looked up
 * @param facts the facts with a value, at most one per kind of the city; a missing kind means no information
 */
public record BuildingCheckResult(City city, List<LookedUpFact> facts) {

    public BuildingCheckResult {
        Objects.requireNonNull(city, "city must not be null");
        facts = List.copyOf(facts);
        requireDistinctKindsOfCity(city, facts);
    }

    /** Returns the fact of the given kind; empty if there is no information about it. */
    public Optional<LookedUpFact> factOf(BuildingCheckKind kind) {
        Objects.requireNonNull(kind, "kind must not be null");
        return facts.stream().filter(lookedUp -> lookedUp.fact().kind() == kind).findFirst();
    }

    /**
     * Returns the reason of the heat pump hint (US-303), which also has the level. Berlin always has one, even without
     * any fact; Hamburg never has one (R-013).
     */
    public Optional<HeatPumpHintReason> heatPumpHint() {
        return switch (city) {
            case HAMBURG -> Optional.empty();
            case BERLIN -> Optional.of(HeatPumpHintRule.reasonFor(buildingType(), buildingAge()));
        };
    }

    private Optional<BuildingTypeCategory> buildingType() {
        return factOf(BuildingCheckKind.BUILDING_TYPE).flatMap(lookedUp -> ((BuildingType) lookedUp.fact()).category());
    }

    private Optional<BuildingAgeClass> buildingAge() {
        return factOf(BuildingCheckKind.BUILDING_AGE).flatMap(lookedUp -> ((BuildingAge) lookedUp.fact()).ageClass());
    }

    private static void requireDistinctKindsOfCity(City city, List<LookedUpFact> facts) {
        Set<BuildingCheckKind> kindsOfCity = CityFacts.kindsOf(city);
        Set<BuildingCheckKind> seenKinds = EnumSet.noneOf(BuildingCheckKind.class);
        for (LookedUpFact lookedUp : facts) {
            BuildingCheckKind kind = lookedUp.fact().kind();
            if (!kindsOfCity.contains(kind)) {
                throw new IllegalArgumentException("the fact " + kind + " does not exist for the city " + city);
            }
            if (!seenKinds.add(kind)) {
                throw new IllegalArgumentException("the fact " + kind + " must not occur twice");
            }
        }
    }
}
