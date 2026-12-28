package de.myheatplan.adapters.importing.hamburg;

import java.util.OptionalInt;
import java.util.regex.Pattern;

/** Parses the shares of buildings in the layers of the Hamburg heat planning, which are whole percentages. */
public final class BuildingSharePercent {

    private static final Pattern SHARE = Pattern.compile("\\d{1,3}");
    private static final int MAX_SHARE = 100;

    private BuildingSharePercent() {}

    /** Returns the share, or empty if the source value is no integer from 0 to 100. */
    public static OptionalInt parse(String sourceValue) {
        if (!SHARE.matcher(sourceValue).matches()) {
            return OptionalInt.empty();
        }
        int share = Integer.parseInt(sourceValue);
        return share <= MAX_SHARE ? OptionalInt.of(share) : OptionalInt.empty();
    }
}
