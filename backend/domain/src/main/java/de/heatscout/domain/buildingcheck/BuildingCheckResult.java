package de.heatscout.domain.buildingcheck;

import de.heatscout.domain.shared.buildingcheck.BuildingCheckKind;
import de.heatscout.domain.shared.heatsupply.City;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Result of a building check lookup (US-301, US-302).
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

    /** STUB of the test phase of #108: replaced by the implementation. */
    public Optional<HeatPumpHintReason> heatPumpHint() {
        throw new UnsupportedOperationException("stub of #108: heatPumpHint() is not implemented yet");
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
