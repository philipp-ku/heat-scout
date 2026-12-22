package de.heatscout.usecases.search;

import de.heatscout.domain.search.AddressMatch;
import java.util.List;

/** Port: finds addresses of the active address index that resemble a search text. */
public interface AddressCandidates {

    /**
     * Returns at most {@code limit} addresses whose search text has at least the given similarity to the text, most
     * similar first.
     */
    List<AddressMatch> search(String text, double similarityThreshold, int limit);
}
