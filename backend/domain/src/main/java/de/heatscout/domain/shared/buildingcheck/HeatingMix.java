package de.heatscout.domain.shared.buildingcheck;

import java.util.Optional;

/** STUB of #110: without behaviour, so that the tests compile. */
public record HeatingMix(Optional<HeatingShares> shares) implements BuildingCheckFact {

    @Override
    public BuildingCheckKind kind() {
        throw new UnsupportedOperationException("STUB of #110");
    }

    @Override
    public boolean hasValue() {
        throw new UnsupportedOperationException("STUB of #110");
    }
}
