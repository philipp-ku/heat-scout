package de.myheatplan.usecases.importing;

import de.myheatplan.domain.shared.buildingcheck.BuildingCheckArea;
import java.util.Objects;

/** A building check area read from a source together with its geometry. */
public record ImportedBuildingCheckArea(BuildingCheckArea area, AreaGeometry geometry) {

    public ImportedBuildingCheckArea {
        Objects.requireNonNull(area, "area must not be null");
        Objects.requireNonNull(geometry, "geometry must not be null");
    }
}
