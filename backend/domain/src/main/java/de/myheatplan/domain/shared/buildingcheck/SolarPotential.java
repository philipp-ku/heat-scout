package de.myheatplan.domain.shared.buildingcheck;

import java.net.URI;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Solar potential of one building.
 *
 * @param capacity the calculated capacity; empty if the source gives no usable value, which is not the same as 0
 * @param monument whether the building is marked as a monument; empty if the source gives no usable value
 * @param calculatorUrl page of the building in the city's solar calculator; empty if the source gives no usable link
 * @param note note about the values; empty if there is nothing to add
 * @param roofSides TDD stub (#192): neither checked nor copied
 */
public record SolarPotential(
        Optional<SolarCapacity> capacity,
        Optional<Boolean> monument,
        Optional<URI> calculatorUrl,
        Optional<SolarNote> note,
        List<RoofSide> roofSides)
        implements BuildingCheckFact {

    public SolarPotential {
        Objects.requireNonNull(capacity, "capacity must not be null");
        Objects.requireNonNull(monument, "monument must not be null");
        Objects.requireNonNull(calculatorUrl, "calculatorUrl must not be null");
        Objects.requireNonNull(note, "note must not be null");
    }

    /** Creates a solar potential of a source without roof sides. */
    public SolarPotential(
            Optional<SolarCapacity> capacity,
            Optional<Boolean> monument,
            Optional<URI> calculatorUrl,
            Optional<SolarNote> note) {
        this(capacity, monument, calculatorUrl, note, List.of());
    }

    /** TDD stub (#192): returns a copy with these sides. */
    public SolarPotential withRoofSides(List<RoofSide> sides) {
        throw new UnsupportedOperationException("TDD stub (#192)");
    }

    @Override
    public BuildingCheckKind kind() {
        return BuildingCheckKind.SOLAR_POTENTIAL;
    }

    @Override
    public boolean hasValue() {
        return capacity.isPresent();
    }
}
