package de.heatscout.usecases.importing;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Data date of a data version together with what it stands for (US-105).
 *
 * @param date the calendar date
 * @param kind whether the date is the import date or the revision date of the source
 */
public record DataDate(LocalDate date, DataDateKind kind) {

    public DataDate {
        Objects.requireNonNull(date, "date must not be null");
        Objects.requireNonNull(kind, "kind must not be null");
    }
}
