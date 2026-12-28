package de.myheatplan.domain.shared.buildingcheck;

import java.util.Objects;
import java.util.Optional;

/**
 * How the buildings of an area are heated today.
 *
 * @param shares the shares per heating type; empty if the source gives no usable ones, which is not the same as 100
 *     percent unknown
 */
public record HeatingMix(Optional<HeatingShares> shares) implements BuildingCheckFact {

    public HeatingMix {
        Objects.requireNonNull(shares, "shares must not be null");
    }

    @Override
    public BuildingCheckKind kind() {
        return BuildingCheckKind.HEATING_MIX;
    }

    @Override
    public boolean hasValue() {
        return shares.isPresent();
    }
}
