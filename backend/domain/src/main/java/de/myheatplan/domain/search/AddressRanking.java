package de.myheatplan.domain.search;

import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.address.AddressSearchText;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Ranks the candidates of an address search and decides the result kind (US-201, #71 decision 3).
 *
 * <p>A candidate is <em>complete</em> if every word of the query is a word of its search text; city words are not
 * query words, because they filter the candidates instead (decision 4). The result is a {@code MATCH} if the query
 * has a house number and exactly one candidate is complete and has its house number with suffix and every word of its
 * street among the query words, so a longer street of another name ("Neue Große Bergstraße") is never a match for its
 * shorter part. Otherwise complete candidates come first, because words that are far apart in the search text lower
 * the similarity of an exact address (#84). Then the candidates are ordered by similarity (descending), by whether they
 * start with the query ("Straße 41 41" before "Berliner Straße 41"), street, house number, suffix (none first) and
 * postcode.
 */
public final class AddressRanking {

    private AddressRanking() {}

    /** Selects the result for the candidates of a query, with at most {@code limit} candidates. */
    public static AddressSearchResult select(AddressQuery query, List<AddressMatch> candidates, int limit) {
        if (candidates.isEmpty()) {
            return AddressSearchResult.notFound();
        }
        Predicate<AddressMatch> complete = match -> isComplete(query, match.address());
        if (query.hasHouseNumber()) {
            List<AddressMatch> matches = candidates.stream()
                    .filter(complete.and(match -> hasQueriedHouseNumber(query, match.address()))
                            .and(match -> namesWholeStreet(query, match.address())))
                    .toList();
            if (matches.size() == 1) {
                return AddressSearchResult.match(matches.getFirst());
            }
        }
        return AddressSearchResult.candidates(candidates.stream()
                .sorted(ranking(query, complete))
                .limit(limit)
                .toList());
    }

    private static boolean isComplete(AddressQuery query, Address address) {
        return Arrays.asList(AddressSearchText.of(address).split(" ")).containsAll(query.words());
    }

    private static boolean startsWith(AddressQuery query, Address address) {
        return (AddressSearchText.of(address) + " ").startsWith(query.text() + " ");
    }

    private static boolean namesWholeStreet(AddressQuery query, Address address) {
        return query.words()
                .containsAll(Arrays.asList(
                        AddressSearchText.normalize(address.street()).split(" ")));
    }

    private static boolean hasQueriedHouseNumber(AddressQuery query, Address address) {
        String houseNumber =
                (address.houseNumber() + address.houseNumberSuffix().orElse("")).toLowerCase(Locale.ROOT);
        return query.words().contains(houseNumber);
    }

    private static Comparator<AddressMatch> ranking(AddressQuery query, Predicate<AddressMatch> complete) {
        Comparator<AddressMatch> bySimilarity = Comparator.comparingDouble(AddressMatch::similarity);
        Comparator<AddressMatch> byBeginning = Comparator.comparing(match -> startsWith(query, match.address()));
        Comparator<AddressMatch> byCompleteness = Comparator.comparing(complete::test);
        return byCompleteness
                .reversed()
                .thenComparing(bySimilarity.reversed())
                .thenComparing(byBeginning.reversed())
                .thenComparing(match -> match.address().street())
                .thenComparingInt(match -> match.address().houseNumber())
                .thenComparing(match -> match.address().houseNumberSuffix().orElse(""))
                .thenComparing(match -> match.address().postcode());
    }
}
