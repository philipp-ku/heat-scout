package de.myheatplan.domain.shared.heatsupply;

import java.time.Year;
import java.util.Objects;
import java.util.Optional;

/** Period in which a heat network connection is expected; at least one bound is set. */
public record ExpectedPeriod(Optional<Year> from, Optional<Year> until) {

    public ExpectedPeriod {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(until, "until must not be null");
        requireAtLeastOneBound(from, until);
        requireUntilNotBeforeFrom(from, until);
    }

    private static void requireAtLeastOneBound(Optional<Year> from, Optional<Year> until) {
        if (from.isEmpty() && until.isEmpty()) {
            throw new IllegalArgumentException("expected period needs at least one bound");
        }
    }

    private static void requireUntilNotBeforeFrom(Optional<Year> from, Optional<Year> until) {
        if (from.isPresent() && until.isPresent() && until.get().isBefore(from.get())) {
            throw new IllegalArgumentException("until " + until.get() + " must not be before from " + from.get());
        }
    }
}
