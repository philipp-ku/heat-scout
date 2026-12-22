package de.heatscout.domain.shared.address;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * The one normalisation of address texts, used for the search text of every stored address and for the search
 * input of a user, so that both compare equal: lower case, {@code ß} to {@code ss}, umlauts to {@code ae/oe/ue},
 * {@code straße/strasse/str.} to {@code str}, punctuation to spaces, collapsed whitespace, and a house number joined
 * with its suffix ({@code 12 a} to {@code 12a}).
 */
public final class AddressSearchText {

    private static final Pattern NO_LETTER_OR_DIGIT = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern STRASSE_AT_WORD_END = Pattern.compile("strasse\\b");
    private static final Pattern NUMBER_AND_SUFFIX = Pattern.compile("\\b(\\d+) (\\p{L})\\b");

    private AddressSearchText() {}

    /**
     * Normalises an address text.
     *
     * @throws IllegalArgumentException if the text has no letter or digit
     */
    public static String normalize(String text) {
        Objects.requireNonNull(text, "text must not be null");
        String normalized = transliterate(text.toLowerCase(Locale.ROOT));
        normalized = NO_LETTER_OR_DIGIT.matcher(normalized).replaceAll(" ").strip();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("an address text must contain a letter or digit");
        }
        normalized = STRASSE_AT_WORD_END.matcher(normalized).replaceAll("str");
        return NUMBER_AND_SUFFIX.matcher(normalized).replaceAll("$1$2");
    }

    /**
     * Returns the search text of an address: street, house number with suffix, postcode, district and the display
     * name of its city.
     */
    public static String of(Address address) {
        Objects.requireNonNull(address, "address must not be null");
        return normalize(address.street() + " " + address.houseNumber()
                + address.houseNumberSuffix().orElse("") + " " + address.postcode() + " " + address.district() + " "
                + address.city().displayName());
    }

    private static String transliterate(String lowerCase) {
        return lowerCase
                .replace("ß", "ss")
                .replace("ä", "ae")
                .replace("ö", "oe")
                .replace("ü", "ue");
    }
}
