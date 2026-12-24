package de.heatscout.usecases.importing;

import java.util.Objects;
import java.util.Optional;

/**
 * Description of a data source that is stored with every data version imported from it (US-105).
 *
 * @param sourceId id of the source in {@code docs/data-sources.md}, e.g. {@code DS-BER-01}
 * @param dataSet data set of the source the import provides
 * @param license license of the source
 * @param attributionText attribution text the license requires; empty if no attribution is required
 */
public record SourceDescription(String sourceId, DataSet dataSet, License license, Optional<String> attributionText) {

    public SourceDescription {
        Objects.requireNonNull(sourceId, "sourceId must not be null");
        if (sourceId.isBlank()) {
            throw new IllegalArgumentException("sourceId must not be blank but was '" + sourceId + "'");
        }
        Objects.requireNonNull(license, "license must not be null");
        Objects.requireNonNull(attributionText, "attributionText must not be null");
        if (attributionText.filter(String::isBlank).isPresent()) {
            throw new IllegalArgumentException("a present attributionText must not be blank");
        }
    }

    /** The key of the data set this description belongs to. */
    public DataSetKey dataSetKey() {
        return new DataSetKey(sourceId, null); // STUB #119: the data set is not passed on yet
    }
}
