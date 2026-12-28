package de.myheatplan.domain.search;

import de.myheatplan.domain.shared.address.AddressSearchText;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Search input of the address search, normalised like the search text of a stored address ({@link
 * AddressSearchText}). Every whole word that names a {@link City} is removed from the text and filters the search
 * to that city. The input is personal data, so neither exception messages nor {@link #toString()} contain it
 * (NFR-001, NFR-002).
 */
public final class AddressQuery {

    private static final int MIN_LENGTH = 3;
    private static final int MAX_LENGTH = 100;
    private static final Pattern POSTCODE = Pattern.compile("\\d{5}");
    private static final Pattern HOUSE_NUMBER = Pattern.compile("\\d{1,4}\\p{L}?");
    private static final Map<String, City> CITIES_BY_WORD = Arrays.stream(City.values())
            .collect(Collectors.toUnmodifiableMap(
                    city -> AddressSearchText.normalize(city.displayName()), Function.identity()));

    private final String text;
    private final List<String> words;
    private final Set<City> cities;

    private AddressQuery(List<String> words, Set<City> cities) {
        this.text = String.join(" ", words);
        this.words = words;
        this.cities = cities;
    }

    /**
     * Parses a search input.
     *
     * @throws IllegalArgumentException if the normalised input without city words has fewer than 3 or more than 100
     *     characters
     */
    public static AddressQuery parse(String input) {
        List<String> allWords = List.of(AddressSearchText.normalize(input).split(" "));
        List<String> words = allWords.stream()
                .filter(word -> !CITIES_BY_WORD.containsKey(word))
                .toList();
        requireValidLength(String.join(" ", words));
        return new AddressQuery(words, citiesNamedBy(allWords));
    }

    private static void requireValidLength(String text) {
        if (text.length() < MIN_LENGTH || text.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "a search query must have between " + MIN_LENGTH + " and " + MAX_LENGTH + " characters");
        }
    }

    private static Set<City> citiesNamedBy(List<String> words) {
        return words.stream().map(CITIES_BY_WORD::get).filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
    }

    /** Returns the normalised text. */
    public String text() {
        return text;
    }

    /** Returns the cities named by the input; empty if it names none. */
    public Set<City> cities() {
        return cities;
    }

    /** Returns the words of the normalised text. */
    List<String> words() {
        return words;
    }

    /** Returns the five-digit words, which are taken as postcodes. */
    public Set<String> postcodes() {
        return words.stream().filter(POSTCODE.asMatchPredicate()).collect(Collectors.toUnmodifiableSet());
    }

    /** Returns whether a word is a house number of up to four digits, optionally followed by a letter. */
    public boolean hasHouseNumber() {
        return words.stream().anyMatch(HOUSE_NUMBER.asMatchPredicate());
    }

    @Override
    public String toString() {
        return "AddressQuery[redacted]";
    }
}
