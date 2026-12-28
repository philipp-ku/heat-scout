package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsXml;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test support: loads the recorded responses of the Hamburg target scenario WFS (DS-HH-04) from {@code
 * src/testFixtures/resources/.../hamburg/wfs/} and derives variants from them (other members, another
 * count in the hits response). Not production code.
 */
public final class HamburgWfsFixtures {

    public static final String TARGET_ONE_AREA_PER_VALUE = "target-one-area-per-value.xml";
    public static final String TARGET_MULTIPART = "target-multipart.xml";
    public static final String TARGET_WITH_HOLE = "target-with-hole.xml";
    public static final String TARGET_INVALID_RING = "target-invalid-ring.xml";
    public static final String HITS = "hits.xml";
    public static final String EXCEPTION_REPORT_UNKNOWN_TYPE = "exception-report-unknown-type.xml";

    /** Recorded {@code numberMatched} of {@code hits.xml}. */
    public static final String RECORDED_NUMBER_MATCHED = "26160";

    /** Recorded text of {@code exception-report-unknown-type.xml}. */
    public static final String UNKNOWN_TYPE_TEXT = "Feature type with name 'does_not_exist' is not served by this WFS.";

    // Area keys of target-one-area-per-value.xml, named after their empfehlung.
    public static final String KEY_DECENTRALISED = "BG09818";
    public static final String KEY_EQUALLY_SUITED = "BG04995";
    public static final String KEY_EXPANSION_FROM_2030 = "BG11124";
    public static final String KEY_EXPANSION_FROM_2026 = "BG10108";
    public static final String KEY_EXISTING_NETWORK = "BG15786";
    public static final String KEY_OWN_INITIATIVE = "BG25019";
    public static final String KEY_EXPANSION_FROM_2035 = "BG04476";
    /** Urban development area without {@code empfehlung} element. */
    public static final String KEY_WITHOUT_RECOMMENDATION = "EBG0010";

    /** Area keys of {@code target-one-area-per-value.xml} in document order. */
    public static final List<String> KEYS_IN_DOCUMENT_ORDER = List.of(
            KEY_DECENTRALISED,
            KEY_EQUALLY_SUITED,
            KEY_EXPANSION_FROM_2030,
            KEY_EXPANSION_FROM_2026,
            KEY_EXISTING_NETWORK,
            KEY_OWN_INITIATIVE,
            KEY_EXPANSION_FROM_2035,
            KEY_WITHOUT_RECOMMENDATION);

    /** Area key of {@code target-multipart.xml} (two polygons). */
    public static final String KEY_MULTIPART = "BG19686";

    /** Area key of {@code target-with-hole.xml} (one polygon with one interior ring). */
    public static final String KEY_WITH_HOLE = "BG23093";

    /** Area key of {@code target-invalid-ring.xml} (ring self-intersection according to JTS). */
    public static final String KEY_INVALID_RING = "BG06543";

    /** JTS validation error message of the geometry of {@code target-invalid-ring.xml}. */
    public static final String RING_SELF_INTERSECTION = "Ring Self-intersection";

    public static final String DECENTRALISED = "Dezentrale Wärmeversorgung";
    public static final String EQUALLY_SUITED = "Für dezentral und Wärmenetz gleichwertig geeignet";
    public static final String EXPANSION_FROM_2026 = "Wärmenetzausbau ab 2026";
    public static final String EXPANSION_FROM_2030 = "Wärmenetzausbau ab 2030";
    public static final String EXPANSION_FROM_2035 = "Wärmenetzausbau ab 2035";
    public static final String EXISTING_NETWORK = "Vorhandenes Wärmenetz und Wärmenetzverdichtung";
    public static final String OWN_INITIATIVE = "Wärmenetzausbau, Eigeninitiative notwendig";

    private static final Pattern AREA_KEY =
            Pattern.compile("<de\\.hh\\.up:gebietseinheit>([^<]*)</de\\.hh\\.up:gebietseinheit>");
    private static final Pattern GEOMETRY = Pattern.compile("(?s) *<de\\.hh\\.up:geom>.*?</de\\.hh\\.up:geom>\n");
    private static final Pattern NUMBER_MATCHED = Pattern.compile("numberMatched=\"[^\"]*\"");

    private HamburgWfsFixtures() {}

    public static String load(String fileName) {
        try (InputStream in = HamburgWfsFixtures.class.getResourceAsStream("wfs/" + fileName)) {
            if (in == null) {
                throw new IllegalStateException("missing test resource wfs/" + fileName);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The member with the given {@code gebietseinheit} from a recorded feature collection. */
    public static String member(String featureCollectionXml, String areaKey) {
        return WfsXml.members(featureCollectionXml).stream()
                .filter(member -> areaKey.equals(areaKeyOf(member)))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no member with gebietseinheit " + areaKey));
    }

    /** The member with the given key from any of the recorded GetFeature responses. */
    public static String recordedMember(String areaKey) {
        return member(load(TARGET_ONE_AREA_PER_VALUE) + load(TARGET_MULTIPART) + load(TARGET_WITH_HOLE), areaKey);
    }

    public static String areaKeyOf(String member) {
        Matcher matcher = AREA_KEY.matcher(member);
        if (!matcher.find()) {
            throw new IllegalArgumentException("member without gebietseinheit");
        }
        return matcher.group(1);
    }

    /**
     * A GetFeature response with the given members, derived from {@code target-one-area-per-value.xml}:
     * like the service it keeps {@code numberMatched="unknown"} and {@code numberReturned="0"}.
     */
    public static String featureCollection(List<String> members) {
        return WfsXml.withMembers(load(TARGET_ONE_AREA_PER_VALUE), members);
    }

    /** A GetFeature response with the recorded members of the given keys, in the given order. */
    public static String featureCollectionWithKeys(List<String> areaKeys) {
        return featureCollection(
                areaKeys.stream().map(HamburgWfsFixtures::recordedMember).toList());
    }

    /** The recorded hits response with another {@code numberMatched} value. */
    public static String hits(String numberMatched) {
        return NUMBER_MATCHED.matcher(load(HITS)).replaceFirst("numberMatched=\"" + numberMatched + "\"");
    }

    /** The recorded hits response without the {@code numberMatched} attribute. */
    public static String hitsWithoutNumberMatched() {
        return NUMBER_MATCHED.matcher(load(HITS)).replaceFirst("");
    }

    /** The first geometry element of a recorded GetFeature response, for the members of other layers. */
    public static String geometry(String fileName) {
        Matcher matcher = GEOMETRY.matcher(load(fileName));
        if (!matcher.find()) {
            throw new IllegalStateException("no geometry in " + fileName);
        }
        return matcher.group();
    }

    /** Whether the request asks only for the number of features. */
    public static boolean isHits(StubRequest request) {
        return "hits".equals(request.parameter("RESULTTYPE"));
    }
}
