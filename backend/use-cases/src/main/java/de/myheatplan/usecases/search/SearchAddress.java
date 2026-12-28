package de.myheatplan.usecases.search;

import de.myheatplan.domain.search.AddressQuery;
import de.myheatplan.domain.search.AddressRanking;
import de.myheatplan.domain.search.AddressSearchResult;
import java.util.Set;

/**
 * Use case: searches an address in the address index (US-201, US-204). A postcode outside the active address index
 * answers {@code OUTSIDE_COVERAGE} before any similarity search (Q-023). It does not log the query (NFR-001,
 * NFR-002).
 */
public final class SearchAddress {

    private final AddressCandidates candidates;
    private final CoveredPostcodes coveredPostcodes;
    private final SearchAddressSettings settings;

    public SearchAddress(
            AddressCandidates candidates, CoveredPostcodes coveredPostcodes, SearchAddressSettings settings) {
        this.candidates = candidates;
        this.coveredPostcodes = coveredPostcodes;
        this.settings = settings;
    }

    /** Searches the addresses that match or resemble the query. */
    public AddressSearchResult search(AddressQuery query) {
        if (hasUncoveredPostcode(query.postcodes())) {
            return AddressSearchResult.outsideCoverage();
        }
        return AddressRanking.select(
                query,
                candidates.search(
                        query.text(), query.cities(), settings.similarityThreshold(), settings.candidatePoolSize()),
                settings.limit());
    }

    private boolean hasUncoveredPostcode(Set<String> postcodes) {
        return !postcodes.isEmpty() && !coveredPostcodes.uncovered(postcodes).isEmpty();
    }
}
