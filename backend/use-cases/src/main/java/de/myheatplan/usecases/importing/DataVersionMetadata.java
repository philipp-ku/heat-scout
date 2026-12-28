package de.myheatplan.usecases.importing;

import de.myheatplan.domain.shared.DataDate;
import java.util.Objects;

/**
 * Metadata stored with every data version: the description of its source and its data date (US-105).
 *
 * @param source description of the source the version was imported from
 * @param dataDate data date of the version
 */
public record DataVersionMetadata(SourceDescription source, DataDate dataDate) {

    public DataVersionMetadata {
        Objects.requireNonNull(source, "source must not be null");
        Objects.requireNonNull(dataDate, "dataDate must not be null");
    }
}
