package de.myheatplan.usecases.search;

import de.myheatplan.domain.search.AddressMatch;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.List;
import java.util.Set;

/** Port: finds addresses of the active address index that resemble a search text. */
public interface AddressCandidates {

    /**
     * Returns at most {@code limit} addresses of the given cities whose search text has at least the given similarity
     * to the text. They are ordered by whether they contain every word of the text, then by similarity (descending),
     * then by whether they start with the text. The text must be normalised like the search text. An empty set of
     * cities means all cities.
     */
    List<AddressMatch> search(String text, Set<City> cities, double similarityThreshold, int limit);
}
