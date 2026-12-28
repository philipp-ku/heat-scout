package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.adapters.importing.wfs.WfsXml;
import java.util.List;
import java.util.function.Function;

/**
 * Test support: short responses in the format of the Hamburg WFS of the current heat supply (DS-HH-01) to a request
 * with only the needed properties, checked against the live service on 2026-12-25. The members are built, not
 * recorded: element names and structure are those of the service, including the {@code objectid} that it returns
 * without being asked. The geometries come from the recorded responses of DS-HH-04, which has the same geometry
 * format. Not production code.
 */
public final class HamburgHeatingMixWfsFixtures {

    public static final String TYPE_NAME = "de.hh.up:aktuelle_waermeversorgung_kwp";

    // Source attributes of the shares, in the order in which the import checks them.
    public static final String HEAT_NETWORK = "waermenetzgebundene_gebaeude";
    public static final String ELECTRIC = "gebaeude_waermeversorgung_elektrisch";
    public static final String BIOGENIC = "gebaeude_waermeversorgung_biogen";
    public static final String FOSSIL = "gebaeude_waermeversorgung_fossil";
    public static final String UNKNOWN = "gebaeude_waermeversorgung_unbekannt";

    /** An area unit of the live service: 0, 21, 0, 78 and 1 percent. */
    public static final String REAL_AREA = "BG17503";

    /** One of the seven area units of the live service without any share. */
    public static final String REAL_AREA_WITHOUT_SHARES = "BG02923";

    private static final String SIMPLE_GEOMETRY =
            HamburgWfsFixtures.geometry(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE);
    private static final String SERVICE_OF_THE_TEMPLATE = "wfs_zielszenario_kwp";
    private static final String SERVICE = "wfs_aktuelle_waermeversorgung_kwp";

    private HamburgHeatingMixWfsFixtures() {}

    /** An area with one valid polygon and the given texts as shares; the element of a null share is absent. */
    public static String member(
            String areaKey, String heatNetwork, String electric, String biogenic, String fossil, String unknown) {
        return "  <wfs:member>\n"
                + "    <" + TYPE_NAME + " xmlns:de.hh.up=\"https://registry.gdi-de.org/id/de.hh.up\">\n"
                + element("gebietseinheit", areaKey)
                + element(HEAT_NETWORK, heatNetwork)
                + element(ELECTRIC, electric)
                + element(BIOGENIC, biogenic)
                + element(FOSSIL, fossil)
                + element(UNKNOWN, unknown)
                + element("objectid", "1")
                + SIMPLE_GEOMETRY
                + "    </" + TYPE_NAME + ">\n"
                + "  </wfs:member>\n";
    }

    /** An area whose five share elements are absent, as in seven area units of the service. */
    public static String memberWithoutShares(String areaKey) {
        return member(areaKey, null, null, null, null, null);
    }

    /** The member with the first geometry of the given recorded DS-HH-04 response. */
    public static String withGeometryOf(String member, String fileName) {
        return WfsXml.replaceOnce(member, SIMPLE_GEOMETRY, HamburgWfsFixtures.geometry(fileName));
    }

    public static String withoutGeometry(String member) {
        return WfsXml.replaceOnce(member, SIMPLE_GEOMETRY, "");
    }

    /** A GetFeature response with the given members; the list may be empty. */
    public static String featureCollection(List<String> members) {
        return WfsXml.withMembers(HamburgWfsFixtures.load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE), members)
                .replace(SERVICE_OF_THE_TEMPLATE, SERVICE);
    }

    /** Answers the hits and GetFeature requests with the given members and their number. */
    public static Function<StubRequest, StubResponse> serving(List<String> members) {
        return servingWithCount(members, String.valueOf(members.size()));
    }

    /** Like {@link #serving}, but the hits response announces the given number. */
    public static Function<StubRequest, StubResponse> servingWithCount(List<String> members, String announcedCount) {
        return request -> StubResponse.ok(
                HamburgWfsFixtures.isHits(request)
                        ? HamburgWfsFixtures.hits(announcedCount)
                        : featureCollection(members));
    }

    private static String element(String name, String textOrNull) {
        return textOrNull == null ? "" : "      <de.hh.up:" + name + ">" + textOrNull + "</de.hh.up:" + name + ">\n";
    }
}
