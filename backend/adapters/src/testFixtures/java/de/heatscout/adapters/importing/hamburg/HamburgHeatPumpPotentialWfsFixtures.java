package de.heatscout.adapters.importing.hamburg;

import de.heatscout.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.heatscout.adapters.importing.wfs.WfsXml;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test support: short responses in the format of the Hamburg heat pump potential WFS (DS-HH-03), checked against the
 * live service on 2026-12-24. The members are built, not recorded: element names and structure are those of the
 * service, texts are shortened and the geometries come from the recorded responses of DS-HH-04, which has the same
 * geometry format. Not production code.
 */
public final class HamburgHeatPumpPotentialWfsFixtures {

    public static final String GROUND_SOURCE_TYPE_NAME = "de.hh.up:erdwaermepumpenpotenzial";
    public static final String AIR_SOURCE_TYPE_NAME = "de.hh.up:luftwaermepumpenpotenzial";

    /** Recorded geometries: one polygon, one polygon with a hole, two polygons, ring self-intersection. */
    public static final String SIMPLE_GEOMETRY = recordedGeometry(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE);

    public static final String GEOMETRY_WITH_HOLE = recordedGeometry(HamburgWfsFixtures.TARGET_WITH_HOLE);
    public static final String MULTIPART_GEOMETRY = recordedGeometry(HamburgWfsFixtures.TARGET_MULTIPART);
    public static final String INVALID_GEOMETRY = recordedGeometry(HamburgWfsFixtures.TARGET_INVALID_RING);

    private static final String SERVICE_OF_THE_TEMPLATE = "wfs_zielszenario_kwp";
    private static final String SERVICE = "wfs_waermepumpenpotenzial";

    private HamburgHeatPumpPotentialWfsFixtures() {}

    /** A ground source area with one valid polygon and the given text as {@code potenzial_erdwaermepumpen}. */
    public static String groundSourceMember(String areaKey, String share) {
        return groundSourceMember(areaKey, share, SIMPLE_GEOMETRY);
    }

    public static String groundSourceMember(String areaKey, String share, String geometry) {
        return member(
                GROUND_SOURCE_TYPE_NAME,
                areaKey,
                element("potenzial_erdwaermepumpen", share) + element("erlaeuterung_erdwp", "Erläuterung"),
                geometry);
    }

    /** A ground source area whose value element is absent, as in 90 areas of the service. */
    public static String groundSourceMemberWithoutShare(String areaKey) {
        return member(GROUND_SOURCE_TYPE_NAME, areaKey, element("erlaeuterung_erdwp", "Erläuterung"), SIMPLE_GEOMETRY);
    }

    /** An air source area with one valid polygon and the given text as {@code potenzial_luftwaermepumpen}. */
    public static String airSourceMember(String areaKey, String share) {
        return airSourceMember(areaKey, share, SIMPLE_GEOMETRY);
    }

    public static String airSourceMember(String areaKey, String share, String geometry) {
        return member(
                AIR_SOURCE_TYPE_NAME,
                areaKey,
                element("potenzial_luftwaermepumpen", share) + element("erlaeuterung_luftwp", "Erläuterung"),
                geometry);
    }

    /** An air source area whose value element is absent, as in 66 areas of the service. */
    public static String airSourceMemberWithoutShare(String areaKey) {
        return member(AIR_SOURCE_TYPE_NAME, areaKey, element("erlaeuterung_luftwp", "Erläuterung"), SIMPLE_GEOMETRY);
    }

    /** A GetFeature response with the given members; the list may be empty. */
    public static String featureCollection(List<String> members) {
        return WfsXml.withMembers(HamburgWfsFixtures.load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE), members)
                .replace(SERVICE_OF_THE_TEMPLATE, SERVICE);
    }

    /** Answers the hits and GetFeature requests of both layers with the given members and their number. */
    public static Function<StubRequest, StubResponse> serving(
            List<String> groundSourceMembers, List<String> airSourceMembers) {
        return request -> {
            List<String> members = isGroundSource(request) ? groundSourceMembers : airSourceMembers;
            return StubResponse.ok(
                    isHits(request)
                            ? HamburgWfsFixtures.hits(String.valueOf(members.size()))
                            : featureCollection(members));
        };
    }

    public static boolean isHits(StubRequest request) {
        return "hits".equals(request.parameter("RESULTTYPE"));
    }

    private static boolean isGroundSource(StubRequest request) {
        String typeName = request.parameter("TYPENAMES");
        if (!GROUND_SOURCE_TYPE_NAME.equals(typeName) && !AIR_SOURCE_TYPE_NAME.equals(typeName)) {
            throw new IllegalArgumentException("unexpected layer " + typeName);
        }
        return GROUND_SOURCE_TYPE_NAME.equals(typeName);
    }

    private static String member(String typeName, String areaKey, String values, String geometry) {
        return "  <wfs:member>\n"
                + "    <" + typeName + " xmlns:de.hh.up=\"https://registry.gdi-de.org/id/de.hh.up\">\n"
                + element("gebietskennung", areaKey)
                + values
                + element("weitere_informationen", "Weitere Informationen")
                + geometry
                + "    </" + typeName + ">\n"
                + "  </wfs:member>\n";
    }

    private static String element(String name, String text) {
        return "      <de.hh.up:" + name + ">" + text + "</de.hh.up:" + name + ">\n";
    }

    /** The first geometry element of a recorded DS-HH-04 response. */
    private static String recordedGeometry(String fileName) {
        Matcher matcher = Pattern.compile("(?s) *<de\\.hh\\.up:geom>.*?</de\\.hh\\.up:geom>\n")
                .matcher(HamburgWfsFixtures.load(fileName));
        if (!matcher.find()) {
            throw new IllegalStateException("no geometry in " + fileName);
        }
        return matcher.group();
    }
}
