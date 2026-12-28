package de.myheatplan.domain.shared.buildingcheck;

import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import java.util.Objects;

/** Area of a city with one building check fact; identified by its source reference and the kind of the fact. */
public record BuildingCheckArea(City city, SourceReference sourceRef, BuildingCheckFact fact) {

    public BuildingCheckArea {
        Objects.requireNonNull(city, "city must not be null");
        Objects.requireNonNull(sourceRef, "sourceRef must not be null");
        Objects.requireNonNull(fact, "fact must not be null");
    }
}
