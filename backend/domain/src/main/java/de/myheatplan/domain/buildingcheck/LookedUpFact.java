package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import java.util.Objects;

/**
 * Fact of a building check result.
 *
 * @param fact the fact; it always has a value
 * @param relation relation of the area of the fact to the location
 * @param source source of the fact
 */
public record LookedUpFact(BuildingCheckFact fact, FactRelation relation, FactSource source) {

    public LookedUpFact {
        Objects.requireNonNull(fact, "fact must not be null");
        Objects.requireNonNull(relation, "relation must not be null");
        Objects.requireNonNull(source, "source must not be null");
        if (!fact.hasValue()) {
            throw new IllegalArgumentException("a looked-up fact must have a value but " + fact.kind() + " has none");
        }
    }
}
