package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.License;
import java.util.Objects;
import java.util.Optional;

/**
 * Source of a building check fact, as stored with the data version of its area (US-301, NFR-011).
 *
 * @param sourceId id of the data source (docs/data-sources.md)
 * @param license license of the data
 * @param attributionText attribution text to show with the fact; empty if the license requires none
 * @param dataDate data date of the version
 */
public record FactSource(String sourceId, License license, Optional<String> attributionText, DataDate dataDate) {

    public FactSource {
        requireNotBlank(sourceId, "sourceId");
        Objects.requireNonNull(license, "license must not be null");
        Objects.requireNonNull(attributionText, "attributionText must not be null");
        attributionText.ifPresent(text -> requireNotBlank(text, "attributionText"));
        Objects.requireNonNull(dataDate, "dataDate must not be null");
    }

    private static void requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank but was '" + value + "'");
        }
    }
}
