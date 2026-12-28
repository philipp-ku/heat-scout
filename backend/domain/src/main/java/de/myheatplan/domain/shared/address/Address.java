package de.myheatplan.domain.shared.address;

import de.myheatplan.domain.shared.heatsupply.City;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Address of the address index as read from the official address data of a city (ADR-0003).
 *
 * @param city city of the address
 * @param sourceKey key of the address in its source, e.g. {@code adr_ident} of DS-BER-02
 * @param street street name
 * @param houseNumber house number, at least 1
 * @param houseNumberSuffix house number suffix in upper case, e.g. {@code A}; a blank suffix becomes empty
 * @param postcode five-digit postcode
 * @param district district (Ortsteil)
 * @param borough borough (Bezirk)
 */
public record Address(
        City city,
        String sourceKey,
        String street,
        int houseNumber,
        Optional<String> houseNumberSuffix,
        String postcode,
        String district,
        String borough) {

    private static final Pattern POSTCODE = Pattern.compile("\\d{5}");

    public Address {
        Objects.requireNonNull(city, "city must not be null");
        requireNotBlank(sourceKey, "sourceKey");
        requireNotBlank(street, "street");
        requirePositive(houseNumber);
        houseNumberSuffix = normalizedSuffix(houseNumberSuffix);
        requireFiveDigits(postcode);
        requireNotBlank(district, "district");
        requireNotBlank(borough, "borough");
    }

    private static void requireNotBlank(String value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }

    private static void requirePositive(int houseNumber) {
        if (houseNumber < 1) {
            throw new IllegalArgumentException("houseNumber must be positive but was " + houseNumber);
        }
    }

    private static Optional<String> normalizedSuffix(Optional<String> suffix) {
        Objects.requireNonNull(suffix, "houseNumberSuffix must not be null");
        return suffix.map(String::strip).filter(text -> !text.isEmpty()).map(text -> text.toUpperCase(Locale.ROOT));
    }

    private static void requireFiveDigits(String postcode) {
        Objects.requireNonNull(postcode, "postcode must not be null");
        if (!POSTCODE.matcher(postcode).matches()) {
            throw new IllegalArgumentException("postcode must have five digits");
        }
    }
}
