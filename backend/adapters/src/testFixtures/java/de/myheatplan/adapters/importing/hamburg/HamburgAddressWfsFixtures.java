package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.adapters.importing.wfs.WfsXml;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Test support: loads the recorded responses of the Hamburg address WFS {@code HH_WFS_DOG} (DS-HH-05) from {@code
 * src/testFixtures/resources/.../hamburg/address-wfs/} and derives variants from them (other members, changed or
 * removed elements, another count in the hits response). Not production code.
 */
public final class HamburgAddressWfsFixtures {

    /** 13 addresses of Rathausmarkt, 20095 Hamburg-Altstadt, Bezirk 1. */
    public static final String RATHAUSMARKT = "addresses-rathausmarkt.xml";

    /** Abbestraße 44 with suffix {@code hth}, 22765 Ottensen, Bezirk 2. */
    public static final String ABBESTRASSE_44_HTH = "address-abbestrasse-44-hth.xml";

    /** Gazellenkamp 74 with suffix {@code a}, 22529 Lokstedt, Bezirk 3. */
    public static final String GAZELLENKAMP_74_A = "address-gazellenkamp-74-a.xml";

    /** Two addresses in Hausbruch whose identifier names the district "hthbruch". */
    public static final String HAUSBRUCH_IRREGULAR_IDENTIFIER = "addresses-hausbruch-irregular-identifier.xml";

    /** Allermöher Deich 33, 21037 Allermöhe, Bezirk 6; its identifier has no street and no postcode. */
    public static final String ALLERMOEHER_DEICH_33 = "address-allermoeher-deich-33-identifier-without-street.xml";

    /** Hits response of {@code dog:Hauskoordinaten}, {@code numberMatched="302573"}. */
    public static final String HITS = "hits.xml";

    /** The 7 features of {@code dog:Regierungsbezirke}. */
    public static final String BOROUGHS = "boroughs.xml";

    /** Hits response of {@code dog:Regierungsbezirke}, {@code numberMatched="7"}. */
    public static final String BOROUGH_HITS = "borough-hits.xml";

    public static final String ADDRESS_TYPE_NAME = "dog:Hauskoordinaten";
    public static final String BOROUGH_TYPE_NAME = "dog:Regierungsbezirke";

    public static final String KEY_RATHAUSMARKT_1 = "02;1;01;102;0102;R0530;1";
    public static final String KEY_RATHAUSMARKT_1_A_BAHNHOF = "02;1;01;102;0102;R0530;1;a bahnhof";
    public static final String KEY_RATHAUSMARKT_2 = "02;1;01;102;0102;R0530;2";
    public static final String KEY_RATHAUSMARKT_3 = "02;1;01;102;0102;R0530;3";
    public static final String KEY_RATHAUSMARKT_11 = "02;1;01;102;0102;R0530;11";
    public static final String KEY_RATHAUSMARKT_17 = "02;1;01;102;0102;R0530;17";
    /** Real feature with {@code dog:hausnummer} {@code 0} and suffix {@code pav.2a}. */
    public static final String KEY_RATHAUSMARKT_0_PAV_2A = "02;1;01;102;0102;R0530;0;pav.2a";

    public static final String KEY_ABBESTRASSE_44_HTH = "02;2;04;213;0213;A0050;44;hth";
    public static final String KEY_GAZELLENKAMP_74_A = "02;3;05;317;0317;G0300;74;a";
    public static final String KEY_CUXHAVENER_STRASSE_84_HTH = "02;7;13;714;0714;C0720;84;hth";
    public static final String KEY_ALLERMOEHER_DEICH_33 = "02;6;09;610;0610;A0790;33";

    /** EPSG:25832 position of Rathausmarkt 1 as recorded. */
    public static final double RATHAUSMARKT_1_EASTING = 565764.174;

    public static final double RATHAUSMARKT_1_NORTHING = 5933975.071;

    /**
     * WGS 84 position of Rathausmarkt 1, computed independently of the code under test from the recorded EPSG:25832
     * position: PostGIS 3.6 {@code ST_Transform} gave 9.992627505 / 53.550543679, an own implementation of the
     * Krüger series for UTM zone 32 on GRS80 gave 9.992627505 / 53.550543672 (2026-12-21).
     */
    public static final double RATHAUSMARKT_1_LONGITUDE = 9.9926275;

    public static final double RATHAUSMARKT_1_LATITUDE = 53.5505437;

    /** The 7 Bezirke as recorded in {@code boroughs.xml}, by {@code dog:regierungsbezirk}. */
    public static final List<String> BOROUGH_NAMES_BY_CODE = List.of(
            "Hamburg-Mitte", "Altona", "Eimsbüttel", "Hamburg-Nord", "Wandsbek", "Bergedorf", "Hamburg-Harburg");

    private static final Pattern ADDRESS_KEY = Pattern.compile("<dog:hausschluessel>([^<]*)</dog:hausschluessel>");
    private static final Pattern BOROUGH_CODE = Pattern.compile("<dog:regierungsbezirk>([^<]*)</dog:regierungsbezirk>");
    private static final Pattern NUMBER_MATCHED = Pattern.compile("numberMatched=\"[^\"]*\"");
    private static final List<String> ADDRESS_FILES = List.of(
            RATHAUSMARKT, ABBESTRASSE_44_HTH, GAZELLENKAMP_74_A, HAUSBRUCH_IRREGULAR_IDENTIFIER, ALLERMOEHER_DEICH_33);

    private HamburgAddressWfsFixtures() {}

    public static String load(String fileName) {
        try (InputStream in = HamburgAddressWfsFixtures.class.getResourceAsStream("address-wfs/" + fileName)) {
            if (in == null) {
                throw new IllegalStateException("missing test resource address-wfs/" + fileName);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // --- addresses ---

    /** The recorded address member with the given {@code hausschluessel} from any of the recorded files. */
    public static String member(String addressKey) {
        return ADDRESS_FILES.stream()
                .flatMap(file -> WfsXml.members(load(file)).stream())
                .filter(member -> addressKey.equals(addressKeyOf(member)))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no member with hausschluessel " + addressKey));
    }

    /** The recorded members with the given keys, in the given order. */
    public static List<String> members(String... addressKeys) {
        return Stream.of(addressKeys).map(HamburgAddressWfsFixtures::member).toList();
    }

    /**
     * An address GetFeature response with the given members, derived from {@code addresses-rathausmarkt.xml}: like
     * the service it keeps {@code numberMatched="unknown"} and {@code numberReturned="0"}.
     */
    public static String featureCollection(List<String> members) {
        return WfsXml.withMembers(load(RATHAUSMARKT), members);
    }

    /** The recorded hits response of the address layer with another {@code numberMatched}. */
    public static String hits(String numberMatched) {
        return NUMBER_MATCHED.matcher(load(HITS)).replaceFirst("numberMatched=\"" + numberMatched + "\"");
    }

    // --- boroughs ---

    /** The recorded borough member with the given {@code dog:regierungsbezirk}. */
    public static String boroughMember(String code) {
        return WfsXml.members(load(BOROUGHS)).stream()
                .filter(member -> code.equals(boroughCodeOf(member)))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no borough with code " + code));
    }

    /** The recorded borough members of the codes 1 to 7. */
    public static List<String> boroughMembers() {
        return WfsXml.members(load(BOROUGHS));
    }

    /** A borough GetFeature response with the given members, derived from {@code boroughs.xml}. */
    public static String boroughCollection(List<String> members) {
        return WfsXml.withMembers(load(BOROUGHS), members);
    }

    /** The recorded hits response of the borough layer with another {@code numberMatched}. */
    public static String boroughHits(String numberMatched) {
        return NUMBER_MATCHED.matcher(load(BOROUGH_HITS)).replaceFirst("numberMatched=\"" + numberMatched + "\"");
    }

    // --- stub responder ---

    /**
     * Answers like the service: per {@code TYPENAMES} the hits response with the number of members of the feature
     * response, or the feature response itself; anything else with HTTP 404.
     */
    public static Function<StubRequest, StubResponse> responder(String boroughBody, String addressBody) {
        return responder(
                boroughBody,
                boroughHits(String.valueOf(WfsXml.members(boroughBody).size())),
                addressBody,
                hits(String.valueOf(WfsXml.members(addressBody).size())));
    }

    /** The recorded boroughs and the given address members, with matching hits. */
    public static Function<StubRequest, StubResponse> responder(List<String> addressMembers) {
        return responder(load(BOROUGHS), featureCollection(addressMembers));
    }

    /** Answers with the given bodies per {@code TYPENAMES} and {@code RESULTTYPE}; anything else with HTTP 404. */
    public static Function<StubRequest, StubResponse> responder(
            String boroughBody, String boroughHitsBody, String addressBody, String addressHitsBody) {
        return request -> {
            boolean hits = isHits(request);
            String typeName = request.parameter("TYPENAMES");
            if (BOROUGH_TYPE_NAME.equals(typeName)) {
                return StubResponse.ok(hits ? boroughHitsBody : boroughBody);
            }
            if (ADDRESS_TYPE_NAME.equals(typeName)) {
                return StubResponse.ok(hits ? addressHitsBody : addressBody);
            }
            return StubResponse.status(404, "unexpected TYPENAMES " + typeName);
        };
    }

    public static boolean isHits(StubRequest request) {
        return "hits".equals(request.parameter("RESULTTYPE"));
    }

    public static boolean isBoroughRequest(StubRequest request) {
        return BOROUGH_TYPE_NAME.equals(request.parameter("TYPENAMES"));
    }

    public static boolean isAddressRequest(StubRequest request) {
        return ADDRESS_TYPE_NAME.equals(request.parameter("TYPENAMES"));
    }

    // --- variants of one member ---

    /**
     * Replaces the text of the element with the given qualified name, e.g. {@code dog:hausnummer}; the start tag may
     * carry attributes such as namespace declarations.
     */
    public static String withValue(String member, String qualifiedName, String value) {
        int from = startOf(member, qualifiedName);
        int textStart = member.indexOf('>', from) + 1;
        int textEnd = member.indexOf("</" + qualifiedName + ">", textStart);
        return member.substring(0, textStart) + value + member.substring(textEnd);
    }

    /**
     * Removes the element with the given qualified name, which must have an end tag, from the start of its line to
     * the end of the line of its end tag, so also a multi-line element such as {@code iso19112:position}.
     */
    public static String withoutElement(String member, String qualifiedName) {
        int from = member.lastIndexOf('\n', startOf(member, qualifiedName)) + 1;
        int endTag = member.indexOf("</" + qualifiedName + ">", from);
        int to = member.indexOf('\n', endTag) + 1;
        return member.substring(0, from) + member.substring(to);
    }

    /** Inserts the given line (without indentation and line feed) before the closing tag of the feature. */
    public static String withExtraElement(String member, String element) {
        String featureEnd = member.contains("</dog:Hauskoordinaten>")
                ? "    </dog:Hauskoordinaten>"
                : "    </dog:Regierungsbezirke>";
        return WfsXml.replaceOnce(member, featureEnd, "      " + element + "\n" + featureEnd);
    }

    public static String replaceOnce(String xml, String target, String replacement) {
        return WfsXml.replaceOnce(xml, target, replacement);
    }

    private static int startOf(String member, String qualifiedName) {
        Matcher matcher =
                Pattern.compile("<" + Pattern.quote(qualifiedName) + "[ >]").matcher(member);
        if (!matcher.find()) {
            throw new IllegalArgumentException("member without element " + qualifiedName);
        }
        int from = matcher.start();
        if (matcher.find()) {
            throw new IllegalArgumentException("member with more than one element " + qualifiedName);
        }
        return from;
    }

    private static String addressKeyOf(String member) {
        return group(ADDRESS_KEY, member, "hausschluessel");
    }

    private static String boroughCodeOf(String member) {
        return group(BOROUGH_CODE, member, "regierungsbezirk");
    }

    private static String group(Pattern pattern, String member, String name) {
        Matcher matcher = pattern.matcher(member);
        if (!matcher.find()) {
            throw new IllegalArgumentException("member without " + name);
        }
        return matcher.group(1);
    }
}
