package de.heatscout.domain.shared.heatsupply;

import java.time.Year;
import java.util.Optional;

/** Period in which a heat network connection is expected; at least one bound is set. */
public record ExpectedPeriod(Optional<Year> from, Optional<Year> until) {
    // Stub for TDD (#22): validation to be implemented
}
