package de.heatscout.domain.search;

import de.heatscout.domain.shared.address.AddressSearchText;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Search input of the address search, normalised like the search text of a stored address ({@link
 * AddressSearchText}). The input is personal data, so neither exception messages nor {@link #toString()} contain it
 * (NFR-001, NFR-002).
 */
public final class AddressQuery {

    private static final int MIN_LENGTH = 3;
    private static final int MAX_LENGTH = 100;
    private static final Pattern POSTCODE = Pattern.compile("\\d{5}");
    private static final Pattern HOUSE_NUMBER = Pattern.compile("\\d{1,4}\\p{L}?");

    private final String text;
    private final List<String> words;

    private AddressQuery(String text) {
        this.text = text;
        this.words = List.of(text.split(" "));
    }

    /**
     * Parses a search input.
     *
     * @throws IllegalArgumentException if the normalised input has fewer than 3 or more than 100 characters
     */
    public static AddressQuery parse(String input) {
        String text = AddressSearchText.normalize(input);
        if (text.length() < MIN_LENGTH || text.length() > MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "a search query must have between " + MIN_LENGTH + " and " + MAX_LENGTH + " characters");
        }
        return new AddressQuery(text);
    }

    /** Returns the normalised text. */
    public String text() {
        return text;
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
