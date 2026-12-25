package de.heatscout.domain.shared.buildingcheck;

import java.net.URI;
import java.util.Optional;

/**
 * Solar potential of one building.
 *
 * <p>STUB for #146: the null checks, {@link #kind()} and {@link #hasValue()} belong to the implementation.
 *
 * @param capacity the calculated capacity; empty if the source gives no usable value, which is not the same as 0
 * @param monument whether the building is marked as a monument; empty if the source gives no usable value
 * @param calculatorUrl page of the building in the city's solar calculator; empty if the source gives no usable link
 */
public record SolarPotential(Optional<SolarCapacity> capacity, Optional<Boolean> monument, Optional<URI> calculatorUrl)
        implements BuildingCheckFact {

    @Override
    public BuildingCheckKind kind() {
        throw new UnsupportedOperationException("stub for #146");
    }

    @Override
    public boolean hasValue() {
        throw new UnsupportedOperationException("stub for #146");
    }
}
