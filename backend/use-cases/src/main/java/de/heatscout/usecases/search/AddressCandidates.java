package de.heatscout.usecases.search;

import de.heatscout.domain.search.AddressMatch;
import de.heatscout.domain.shared.heatsupply.City;
import java.util.List;
import java.util.Set;

/** Port: finds addresses of the active address index that resemble a search text. */
public interface AddressCandidates {

    /**
     * Returns at most {@code limit} addresses of the given cities whose search text has at least the given similarity
     * to the text: addresses that contain every word of the text first, then most similar
     * first, then those that start with the text. An empty set of cities means all cities.
     */
    List<AddressMatch> search(String text, Set<City> cities, double similarityThreshold, int limit);
}
