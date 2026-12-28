package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.adapters.importing.wfs.WfsXml;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test support: loads the recorded responses of the Berlin ground-source yield layer (DS-BER-05) from {@code
 * src/testFixtures/resources/.../berlin/ground-source-yield-wfs/}, derives members with other keys, values and
 * geometries from them and answers the paged requests of {@link BerlinWfsClient}. Not production code.
 */
public final class BerlinGroundSourceYieldWfsFixtures {

    public static final String TYPE_NAME = "ua_geothermisches_potenzial:lb_geopot_2400100_fl";

    /** Recorded areas 5, 27, 93, 128 (with a hole), 375 (collapsed ring) and 689 (without a value). */
    public static final String SIX_AREAS = "lb_geopot_2400100_fl-six-areas.xml";

    /** Recorded area 711, the only one with the value {@link #WATER}, without its geometry of 1.1 MB. */
    public static final String WATER_WITHOUT_GEOMETRY = "lb_geopot_2400100_fl-water-without-geometry.xml";

    /** The six classes of {@code entzug} in W/m; the last two occur only in other layers of the service. */
    public static final String UP_TO_25 = "≤ 25";

    public static final String FROM_25_TO_30 = "> 25 - 30";
    public static final String FROM_30_TO_35 = "> 30 - 35";
    public static final String FROM_35_TO_40 = "> 35 - 40";
    public static final String FROM_40_TO_45 = "> 40 - 45";
    public static final String ABOVE_45 = "> 45";

    /** Water, the only value of {@code entzug} that is no class. */
    public static final String WATER = "Gewässer";

    /** Key of the recorded area with the value {@link #WATER}. */
    public static final String WATER_AREA = "711";

    /** Key of a recorded area whose only ring has just two distinct points, so the ring encloses nothing. */
    public static final String COLLAPSED_AREA = "375";

    /** Validation message of {@link #COLLAPSED_AREA}. */
    public static final String TOO_FEW_POINTS = "Too few distinct points in geometry component";

    /** Small recorded area without a hole; template of the derived members. */
    private static final String TEMPLATE_AREA = "5";

    private static final Pattern GEOMETRY =
            Pattern.compile("(?s) *<ua_geothermisches_potenzial:geom>.*?</ua_geothermisches_potenzial:geom>\n");

    private BerlinGroundSourceYieldWfsFixtures() {}

    /** The recorded response with six areas, unchanged. */
    public static String recordedResponse() {
        return load(SIX_AREAS);
    }

    /** The recorded area with the given {@code id}. */
    public static String recordedMember(String areaKey) {
        return WfsXml.members(recordedResponse()).stream()
                .filter(member -> member.contains(keyElement(areaKey)))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no recorded area " + areaKey));
    }

    /** The recorded area {@link #WATER_AREA} with the geometry of a small area. */
    public static String waterMember() {
        String recorded = WfsXml.members(load(WATER_WITHOUT_GEOMETRY)).getFirst();
        String keyLine = keyElement(WATER_AREA) + "\n";
        return WfsXml.replaceOnce(recorded, keyLine, keyLine + geometryOf(recordedMember(TEMPLATE_AREA)));
    }

    /** An area with the given text as {@code entzug}. */
    public static String member(String areaKey, String value) {
        return memberWithValueElement(areaKey, valueElement(value));
    }

    /** An area whose value element is absent. */
    public static String memberWithoutValue(String areaKey) {
        return memberWithValueElement(areaKey, "");
    }

    /** The given member with the invalid geometry of {@link #COLLAPSED_AREA}. */
    public static String withCollapsedGeometry(String member) {
        return withGeometry(member, geometryOf(recordedMember(COLLAPSED_AREA)));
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

    private static String load(String fileName) {
        return WfsFixtures.loadResource("ground-source-yield-wfs/" + fileName);
    }

    private static String memberWithValueElement(String areaKey, String valueElement) {
        String template = WfsXml.replaceOnce(recordedMember(TEMPLATE_AREA), valueElement(FROM_30_TO_35), valueElement);
        return WfsXml.replaceOnce(template, keyElement(TEMPLATE_AREA), keyElement(areaKey))
                .replace("lb_geopot_2400100_fl." + TEMPLATE_AREA, "lb_geopot_2400100_fl." + areaKey);
    }

    private static String valueElement(String value) {
        return "      <ua_geothermisches_potenzial:entzug>" + value.replace(">", "&gt;")
                + "</ua_geothermisches_potenzial:entzug>\n";
    }

    private static String keyElement(String areaKey) {
        return "<ua_geothermisches_potenzial:id>" + areaKey + "</ua_geothermisches_potenzial:id>";
    }

    private static String withGeometry(String member, String geometry) {
        return WfsXml.replaceOnce(member, geometryOf(member), geometry);
    }

    private static String geometryOf(String member) {
        Matcher matcher = GEOMETRY.matcher(member);
        if (!matcher.find()) {
            throw new IllegalArgumentException("member without geometry");
        }
        return matcher.group();
    }
}
