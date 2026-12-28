package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.adapters.importing.wfs.WfsXml;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test support: loads the recorded response of the Berlin geothermal permission layer (DS-BER-03) from {@code
 * src/testFixtures/resources/.../berlin/geothermal-permission-wfs/}, derives members with other keys, values and
 * geometries from it and answers the paged requests of {@link BerlinWfsClient}. Not production code.
 */
public final class BerlinGeothermalPermissionWfsFixtures {

    public static final String TYPE_NAME = "geologie_rupelton:b_geologie_rupelton_fl";

    /** Recorded areas 7, 416, 604, 862, 1314 (with a hole) and 1443, together with all five values. */
    public static final String SIX_AREAS = "b_geologie_rupelton_fl-six-areas.xml";

    /** The five values of {@code typ}. */
    public static final String NO_FURTHER_MEASURES = "kein weiteres Handlungserfordernis";

    public static final String FIRST_BOREHOLE_SUPERVISED =
            "geologische Begleitung mindestens der ersten Bohrung des Vorhabens erforderlich";
    public static final String ALL_BOREHOLES_SUPERVISED_AND_MONITORED =
            "geologische Begleitung sowie automatisierte Überwachung und Dokumentation der Abdichtung aller Bohrungen"
                    + " erforderlich";
    public static final String NOT_PERMITTED = "Erdwärmenutzung nicht zulässig (Wasserschutzgebiete)";
    public static final String WATER = "Gewässer";

    /** Small recorded area without a hole; template of the derived members. */
    private static final String TEMPLATE_AREA = "604";

    private static final Pattern GEOMETRY =
            Pattern.compile("(?s) *<geologie_rupelton:geom>.*?</geologie_rupelton:geom>\n");
    private static final Pattern COORDINATES = Pattern.compile("<gml:posList>[^<]*</gml:posList>");

    /** Built, because the only invalid geometry of the service (area 820) has 5,630 points: a ring that crosses itself. */
    public static final String INVALID_GEOMETRY = COORDINATES
            .matcher(geometryOf(recordedMember(TEMPLATE_AREA)))
            .replaceFirst("<gml:posList>389600 5818800 389640 5818840 389640 5818800 389600 5818840 389600 5818800"
                    + "</gml:posList>");

    /** Validation message of {@link #INVALID_GEOMETRY}. */
    public static final String SELF_INTERSECTION = "Self-intersection";

    private BerlinGeothermalPermissionWfsFixtures() {}

    /** The recorded response, unchanged. */
    public static String recordedResponse() {
        return WfsFixtures.loadResource("geothermal-permission-wfs/" + SIX_AREAS);
    }

    /** The recorded area with the given {@code id}. */
    public static String recordedMember(String areaKey) {
        return WfsXml.members(recordedResponse()).stream()
                .filter(member -> member.contains(keyElement(areaKey)))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no recorded area " + areaKey));
    }

    /** An area with the given text as {@code typ}. */
    public static String member(String areaKey, String value) {
        return memberWithValueElement(areaKey, "      <geologie_rupelton:typ>" + value + "</geologie_rupelton:typ>\n");
    }

    /** An area whose value element is absent. */
    public static String memberWithoutValue(String areaKey) {
        return memberWithValueElement(areaKey, "");
    }

    /** The given member with another geometry element. */
    public static String withGeometry(String member, String geometry) {
        return WfsXml.replaceOnce(member, geometryOf(member), geometry);
    }

    /** The given member without its geometry element. */
    public static String withoutGeometry(String member) {
        return withGeometry(member, "");
    }

    /** A page with the given members, which may be none. */
    public static String page(int numberMatched, List<String> members) {
        return WfsFixtures.page(recordedResponse(), String.valueOf(numberMatched), members);
    }

    /** Answers with the page that {@code STARTINDEX} and {@code COUNT} ask for, members in the given order. */
    public static Function<StubRequest, StubResponse> serving(List<String> members) {
        return request -> {
            if (!TYPE_NAME.equals(request.parameter("TYPENAMES"))) {
                throw new IllegalArgumentException("unexpected layer " + request.parameter("TYPENAMES"));
            }
            return StubResponse.ok(page(members.size(), WfsFixtures.requestedMembers(request, members)));
        };
    }

    private static String memberWithValueElement(String areaKey, String valueElement) {
        String recordedValue = "      <geologie_rupelton:typ>" + NOT_PERMITTED + "</geologie_rupelton:typ>\n";
        String template = WfsXml.replaceOnce(recordedMember(TEMPLATE_AREA), recordedValue, valueElement);
        return WfsXml.replaceOnce(template, keyElement(TEMPLATE_AREA), keyElement(areaKey))
                .replace("b_geologie_rupelton_fl." + TEMPLATE_AREA, "b_geologie_rupelton_fl." + areaKey);
    }

    private static String keyElement(String areaKey) {
        return "<geologie_rupelton:id>" + areaKey + "</geologie_rupelton:id>";
    }

    private static String geometryOf(String member) {
        Matcher matcher = GEOMETRY.matcher(member);
        if (!matcher.find()) {
            throw new IllegalArgumentException("member without geometry");
        }
        return matcher.group();
    }
}
