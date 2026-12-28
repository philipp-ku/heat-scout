package de.myheatplan.adapters.importing.berlin;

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
 * Test support: loads the recorded Berlin WFS responses from {@code src/testFixtures/resources/.../berlin/wfs/}
 * and derives variants from them (other members, other paging attributes). Not production code.
 */
public final class WfsFixtures {

    public static final String AE_THREE_AREAS = "ae-three-areas.xml";
    public static final String AE_MULTIPART_WITH_HOLES = "ae-multipart-with-holes.xml";
    public static final String AD_THREE_AREAS = "ad-three-areas.xml";
    public static final String AC_THREE_AREAS = "ac-three-areas.xml";
    public static final String AB_THREE_AREAS = "ab-three-areas.xml";
    public static final String AA_THREE_AREAS = "aa-three-areas.xml";
    public static final String AA_PAGE_WITH_NEXT = "aa-page-with-next.xml";
    public static final String EXCEPTION_REPORT_UNKNOWN_TYPE = "exception-report-unknown-type.xml";

    public static final String KEY_EXISTING_NETWORK = "0100980021000400";
    public static final String KEY_NO_VALUES = "0100988021000000";
    public static final String KEY_PLANNED_EXTENSION = "0100990071000000";
    public static final String KEY_MULTIPART = "1901686051000500";

    private static final Pattern AREA_KEY = Pattern.compile("<waermeplanung:schl5>([^<]*)</waermeplanung:schl5>");
    private static final Pattern NUMBER_MATCHED = Pattern.compile("numberMatched=\"[^\"]*\"");
    private static final Pattern NUMBER_RETURNED = Pattern.compile("numberReturned=\"[^\"]*\"");

    private WfsFixtures() {}

    public static String load(String fileName) {
        return loadResource("wfs/" + fileName);
    }

    /** Loads a recorded response by its path relative to the resources of this package. */
    static String loadResource(String path) {
        try (InputStream in = WfsFixtures.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("missing test resource " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The members of the page that {@code STARTINDEX} and {@code COUNT} of the request ask for. */
    static List<String> requestedMembers(StubRequest request, List<String> members) {
        int start = Math.min(request.startIndex(), members.size());
        int end = Math.min(start + Integer.parseInt(request.parameter("COUNT")), members.size());
        return members.subList(start, end);
    }

    /** The {@code wfs:member} elements of a recorded feature collection, in document order. */
    public static List<String> members(String featureCollectionXml) {
        return WfsXml.members(featureCollectionXml);
    }

    /** The member of a recorded feature collection with the given {@code schl5}. */
    public static String member(String featureCollectionXml, String areaKey) {
        return members(featureCollectionXml).stream()
                .filter(member -> areaKey.equals(areaKeyOf(member)))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no member with schl5 " + areaKey));
    }

    public static String areaKeyOf(String member) {
        Matcher matcher = AREA_KEY.matcher(member);
        if (!matcher.find()) {
            throw new IllegalArgumentException("member without schl5");
        }
        return matcher.group(1);
    }

    /**
     * A page derived from a recorded feature collection: same root element and namespaces, the given
     * members, {@code numberReturned} set to their count and {@code numberMatched} to the given value.
     */
    public static String page(String templateXml, String numberMatched, List<String> members) {
        String page = WfsXml.withMembers(templateXml, members);
        page = NUMBER_MATCHED.matcher(page).replaceFirst("numberMatched=\"" + numberMatched + "\"");
        return NUMBER_RETURNED.matcher(page).replaceFirst("numberReturned=\"" + members.size() + "\"");
    }

    /** A page with the members of the given area keys, taken from the template, numberMatched = count. */
    public static String pageWithKeys(String templateXml, List<String> areaKeys) {
        List<String> members =
                areaKeys.stream().map(key -> member(templateXml, key)).toList();
        return page(templateXml, String.valueOf(members.size()), members);
    }

    /** Replaces exactly one occurrence of {@code target}; fails if it occurs not exactly once. */
    public static String replaceOnce(String xml, String target, String replacement) {
        return WfsXml.replaceOnce(xml, target, replacement);
    }
}
