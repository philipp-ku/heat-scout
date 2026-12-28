package de.myheatplan.usecases.importing;

import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import java.util.Objects;

/** A heat supply area read from a source together with its geometry. */
public record ImportedArea(HeatSupplyArea area, AreaGeometry geometry) {

    public ImportedArea {
        Objects.requireNonNull(area, "area must not be null");
        Objects.requireNonNull(geometry, "geometry must not be null");
    }
}
