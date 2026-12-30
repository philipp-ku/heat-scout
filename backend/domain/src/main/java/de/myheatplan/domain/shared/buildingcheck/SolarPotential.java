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
 * @param roofSides the suitable sides of the roof; empty if the source gives no usable ones, and always empty without a
 *     power above 0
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
        roofSides = List.copyOf(roofSides);
        if (!roofSides.isEmpty()
                && capacity.filter(SolarCapacity::hasSuitableRoofArea).isEmpty()) {
            throw new IllegalArgumentException("roof sides need a power above 0 but the capacity was " + capacity);
        }
    }

    /** Creates a solar potential without roof sides. */
    public SolarPotential(
            Optional<SolarCapacity> capacity,
            Optional<Boolean> monument,
            Optional<URI> calculatorUrl,
            Optional<SolarNote> note) {
        this(capacity, monument, calculatorUrl, note, List.of());
    }

    /** Returns a copy with the given roof sides instead of its own. */
    public SolarPotential withRoofSides(List<RoofSide> sides) {
        return new SolarPotential(capacity, monument, calculatorUrl, note, sides);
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
