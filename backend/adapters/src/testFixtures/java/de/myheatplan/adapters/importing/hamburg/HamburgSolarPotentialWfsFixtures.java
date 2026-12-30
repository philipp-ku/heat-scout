package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.adapters.importing.wfs.WfsXml;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Test support: short responses in the format of the Hamburg solar potential WFS (DS-HH-06, #159). The members are
 * built, not recorded: element names, structure and the texts of the classes 2, 6 and 8 are those of the service, the
 * building ids, numbers, links and geometries are invented. Not production code.
 */
public final class HamburgSolarPotentialWfsFixtures {

    public static final String TYPE_NAME = "de.hh.up:gebaeude";

    public static final String CLASS_2 = "Eignung 2 (geeignet, hohe Einstrahlung)";
    public static final String CLASS_6 = "Eignung 6 (geringe Einstrahlung / weniger geeignet / vor Ort zu prüfen)";
    public static final String CLASS_8 = "Eignung 8 (kein Gebäude erkannt (Boden))";

    /** Easting of the south-west corner of {@link #member(String)}. */
    public static final int EASTING = 565_000;

    /** Northing of the south-west corner of every building. */
    public static final int NORTHING = 5_934_000;

    /** Validation message of the geometry of {@link #withInvalidGeometry(String)}. */
    public static final String SELF_INTERSECTION = "Self-intersection";

    private static final String PREFIX = "de.hh.up:";
    private static final int SIDE = 10;
    private static final String SERVICE_OF_THE_TEMPLATE = "wfs_zielszenario_kwp";
    private static final String SERVICE = "wfs_solarpotenzialanalyse";
    private static final Pattern GEOMETRY = Pattern.compile("(?s) *<de\\.hh\\.up:geom>.*?</de\\.hh\\.up:geom>\n");
    private static final Pattern COORDINATES = Pattern.compile("<gml:posList>[^<]*</gml:posList>");

    private HamburgSolarPotentialWfsFixtures() {}

    /** A suitable building: class 2, 12.5 kWp, 80 m² and the link of {@link #linkOf(String)}. */
    public static String member(String id) {
        return member(id, EASTING);
    }

    /** Like {@link #member(String)}, a square of 10 m whose south-west corner has the given easting. */
    public static String member(String id, int easting) {
        return "  <wfs:member>\n"
                + "    <" + TYPE_NAME + " xmlns:de.hh.up=\"https://registry.gdi-de.org/id/de.hh.up\">\n"
                + element("buildingid", id)
                + element("eignung", CLASS_2)
                + element("power", "12.5")
                + element("pvarea", "80.0")
                + element("calcurl_pv", linkOf(id))
                + geometry(id + "-" + easting, square(easting))
                + "    </" + TYPE_NAME + ">\n"
                + "  </wfs:member>\n";
    }

    /** A building of class 6: 0 kWp, the given area and no link, like in the service. */
    public static String memberWithoutSuitableRoof(String id, String area) {
        return withoutValue(withValues(member(id), CLASS_6, "0.0", area), "calcurl_pv");
    }

    /** A building of class 8: 0 kWp, 0 m² and no link, like in the service. */
    public static String memberThatIsNoBuilding(String id) {
        return withoutValue(withValues(member(id), CLASS_8, "0.0", "0.0"), "calcurl_pv");
    }

    /** The link of the building with the given id in the solar calculator. */
    public static String linkOf(String id) {
        return "https://hamburg.o.geoplex.de/solar/app?building=" + id;
    }

    /** The given member with another text of the attribute; the text must be escaped for XML. */
    public static String withValue(String member, String attribute, String value) {
        return WfsXml.replaceOnce(member, elementOf(member, attribute), element(attribute, value));
    }

    /** The given member without the element of the attribute. */
    public static String withoutValue(String member, String attribute) {
        return WfsXml.replaceOnce(member, elementOf(member, attribute), "");
    }

    /** The given member without its geometry element. */
    public static String withoutGeometry(String member) {
        return GEOMETRY.matcher(member).replaceFirst("");
    }

    /** The given member with a ring that crosses itself. */
    public static String withInvalidGeometry(String member) {
        return COORDINATES
                .matcher(member)
                .replaceFirst("<gml:posList>565000 5934000 565040 5934040 565040 5934000 565000 5934040 565000 5934000"
                        + "</gml:posList>");
    }

    /** A GetFeature response with the given members; the list may be empty. */
    public static String featureCollection(List<String> members) {
        return HamburgWfsFixtures.featureCollection(members).replace(SERVICE_OF_THE_TEMPLATE, SERVICE);
    }

    /** Answers the hits and the GetFeature request of the layer with the given members and their number. */
    public static Function<StubRequest, StubResponse> serving(List<String> members) {
        return serving(members, members.size());
    }

    /** Like {@link #serving(List)}, but the hits response announces the given number. */
    public static Function<StubRequest, StubResponse> serving(List<String> members, int announced) {
        return servingLayer(TYPE_NAME, members, announced);
    }

    /** Like {@link #serving(List)}, but the GetFeature request is answered with HTTP 500. */
    public static Function<StubRequest, StubResponse> servingOnlyTheHits(List<String> members) {
        return withFailingFeatures(serving(members));
    }

    static Function<StubRequest, StubResponse> servingLayer(String typeName, List<String> members, int announced) {
        return request -> {
            if (!typeName.equals(request.parameter("TYPENAMES"))) {
                return StubResponse.status(404, "unexpected layer");
            }
            return StubResponse.ok(
                    isHits(request) ? HamburgWfsFixtures.hits(String.valueOf(announced)) : featureCollection(members));
        };
    }

    static Function<StubRequest, StubResponse> withFailingFeatures(Function<StubRequest, StubResponse> responder) {
        return request ->
                isHits(request) ? responder.apply(request) : StubResponse.status(500, "Internal Server Error");
    }

    public static boolean isHits(StubRequest request) {
        return "hits".equals(request.parameter("RESULTTYPE"));
    }

    private static String withValues(String member, String suitability, String power, String area) {
        return withValue(withValue(withValue(member, "eignung", suitability), "power", power), "pvarea", area);
    }

    private static String element(String name, String text) {
        return "      <" + PREFIX + name + ">" + text + "</" + PREFIX + name + ">\n";
    }

    /** The complete line of the attribute element. */
    private static String elementOf(String member, String attribute) {
        return member.lines()
                        .filter(line -> line.contains("<" + PREFIX + attribute + ">"))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("member without " + attribute))
                + "\n";
    }

    private static String geometry(String gmlId, String coordinates) {
        return "      <de.hh.up:geom>\n"
                + "        <gml:Polygon gml:id=\"GEOMETRY_" + gmlId + "\" srsName=\"EPSG:25832\">\n"
                + "          <gml:exterior>\n"
                + "            <gml:LinearRing>\n"
                + "              <gml:posList>" + coordinates + "</gml:posList>\n"
                + "            </gml:LinearRing>\n"
                + "          </gml:exterior>\n"
                + "        </gml:Polygon>\n"
                + "      </de.hh.up:geom>\n";
    }

    private static String square(int easting) {
        int east = easting + SIDE;
        int north = NORTHING + SIDE;
        return "%d %d %d %d %d %d %d %d %d %d"
                .formatted(easting, NORTHING, east, NORTHING, east, north, easting, north, easting, NORTHING);
    }
}
