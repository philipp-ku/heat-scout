package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.adapters.importing.wfs.WfsXml;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test support: loads the recorded responses of the Berlin address WFS (DS-BER-02) from {@code
 * src/testFixtures/resources/.../berlin/address-wfs/} and derives pages from them. Not production code.
 */
public final class BerlinAddressWfsFixtures {

    /** Werderstraße 20 (no suffix) and Werderstraße 20 A, page 1 of the service sorted by adr_ident. */
    public static final String FIRST_PAGE = "addresses-first-page.xml";

    /** Rathausstraße 15, 10178 Mitte, Mitte. */
    public static final String RATHAUSSTRASSE_15 = "address-rathausstrasse-15.xml";

    public static final String TYPE_NAME = "adressen_rbs:adressen_rbs";

    public static final String KEY_WERDERSTRASSE_20 = "0000000001";
    public static final String KEY_WERDERSTRASSE_20A = "0000000002";
    public static final String KEY_RATHAUSSTRASSE_15 = "0000144008";

    /** EPSG:25833 position of Rathausstraße 15 as recorded. */
    public static final double RATHAUSSTRASSE_15_EASTING = 391993.918;

    public static final double RATHAUSSTRASSE_15_NORTHING = 5819903.527;

    private static final Pattern ADDRESS_KEY =
            Pattern.compile("<adressen_rbs:adr_ident>([^<]*)</adressen_rbs:adr_ident>");
    private static final Pattern NUMBER_MATCHED = Pattern.compile("numberMatched=\"[^\"]*\"");
    private static final Pattern NUMBER_RETURNED = Pattern.compile("numberReturned=\"[^\"]*\"");

    private BerlinAddressWfsFixtures() {}

    public static String load(String fileName) {
        try (InputStream in = BerlinAddressWfsFixtures.class.getResourceAsStream("address-wfs/" + fileName)) {
            if (in == null) {
                throw new IllegalStateException("missing test resource address-wfs/" + fileName);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The three recorded members in adr_ident order: Werderstraße 20, Werderstraße 20 A, Rathausstraße 15. */
    public static List<String> allMembers() {
        return List.of(member(KEY_WERDERSTRASSE_20), member(KEY_WERDERSTRASSE_20A), member(KEY_RATHAUSSTRASSE_15));
    }

    /** The recorded member with the given adr_ident. */
    public static String member(String addressKey) {
        return List.of(load(FIRST_PAGE), load(RATHAUSSTRASSE_15)).stream()
                .flatMap(xml -> WfsXml.members(xml).stream())
                .filter(member -> addressKey.equals(addressKeyOf(member)))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no member with adr_ident " + addressKey));
    }

    /**
     * A page derived from the recorded first page: same root element and namespaces, the given members, {@code
     * numberReturned} set to their count and {@code numberMatched} to the given value.
     */
    public static String page(String numberMatched, List<String> members) {
        String page = WfsXml.withMembers(load(FIRST_PAGE), members);
        page = NUMBER_MATCHED.matcher(page).replaceFirst("numberMatched=\"" + numberMatched + "\"");
        return NUMBER_RETURNED.matcher(page).replaceFirst("numberReturned=\"" + members.size() + "\"");
    }

    /** Replaces exactly one occurrence of {@code target}; fails if it occurs not exactly once. */
    public static String replaceOnce(String xml, String target, String replacement) {
        return WfsXml.replaceOnce(xml, target, replacement);
    }

    private static String addressKeyOf(String member) {
        Matcher matcher = ADDRESS_KEY.matcher(member);
        if (!matcher.find()) {
            throw new IllegalArgumentException("member without adr_ident");
        }
        return matcher.group(1);
    }
}
