package de.myheatplan.domain.shared.heatsupply;

import java.util.Objects;

/** Reference to the data source and the area key used there. */
public record SourceReference(String sourceId, String areaKey) {

    public SourceReference {
        requireNotBlank(sourceId, "sourceId");
        requireNotBlank(areaKey, "areaKey");
    }

    private static void requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank but was '" + value + "'");
        }
    }
}
