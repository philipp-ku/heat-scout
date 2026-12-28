package de.myheatplan.usecases.importing;

import java.util.Objects;

/**
 * Identifies one data set of one source (ADR-0015).
 *
 * @param sourceId id of the source in {@code docs/data-sources.md}, e.g. {@code DS-BER-01}
 * @param dataSet data set of the source
 */
public record DataSetKey(String sourceId, DataSet dataSet) {

    public DataSetKey {
        Objects.requireNonNull(sourceId, "sourceId must not be null");
        if (sourceId.isBlank()) {
            throw new IllegalArgumentException("sourceId must not be blank but was '" + sourceId + "'");
        }
        Objects.requireNonNull(dataSet, "dataSet must not be null");
    }

    /** Text form for messages, e.g. {@code DS-BER-01 (HEAT_SUPPLY_AREAS)}. */
    @Override
    public String toString() {
        return sourceId + " (" + dataSet + ")";
    }
}
