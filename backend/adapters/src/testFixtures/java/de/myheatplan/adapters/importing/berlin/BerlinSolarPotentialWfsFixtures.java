package de.myheatplan.adapters.importing.berlin;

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

/**
 * Test support: loads the recorded response of the Berlin solar potential layer (DS-BER-04) from {@code
 * src/testFixtures/resources/.../berlin/solar-wfs/}, derives members with other ids, values and geometries from it and
 * answers the paged requests of {@link BerlinWfsClient}. Not production code.
 */
public final class BerlinSolarPotentialWfsFixtures {

    public static final String TYPE_NAME = "ua_solarpotenzial_solarrechner:c_gebaeude";

    /** Recorded buildings 1 (100 modules), 187 (0 modules, area 6.0) and 16271 (-1 module, monument). */
    public static final String THREE_BUILDINGS = "c_gebaeude-three-buildings.xml";

    /** Validation message of the geometry of {@link #withInvalidGeometry(String)}. */
    public static final String SELF_INTERSECTION = "Self-intersection";

    private static final String PREFIX = "ua_solarpotenzial_solarrechner:";
    private static final Pattern GEOMETRY = Pattern.compile("(?s) *<" + PREFIX + "geom>.*?</" + PREFIX + "geom>\n");
    private static final Pattern COORDINATES = Pattern.compile("<gml:posList>[^<]*</gml:posList>");

    private BerlinSolarPotentialWfsFixtures() {}

    public static String load(String fileName) {
        try (InputStream in = BerlinSolarPotentialWfsFixtures.class.getResourceAsStream("solar-wfs/" + fileName)) {
            if (in == null) {
                throw new IllegalStateException("missing test resource solar-wfs/" + fileName);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The recorded building 1 with another id: 252 m², 100 modules, 40 kWp, no monument. */
    public static String member(String id) {
        String recorded = WfsXml.members(load(THREE_BUILDINGS)).getFirst();
        return withValue(recorded, "id", id).replace("\"c_gebaeude.1", "\"c_gebaeude." + id);
    }

    /** The given member with another text of the attribute; the text must be escaped for XML. */
    public static String withValue(String member, String attribute, String value) {
        String element = "<" + PREFIX + attribute + ">";
        return WfsXml.replaceOnce(
                member, elementOf(member, attribute), "      " + element + value + "</" + element.substring(1) + "\n");
    }

    /** The given member without the element of the attribute. */
    public static String withoutValue(String member, String attribute) {
        return WfsXml.replaceOnce(member, elementOf(member, attribute), "");
    }

    /** The given member without its geometry element. */
    public static String withoutGeometry(String member) {
        return WfsXml.replaceOnce(member, geometryOf(member), "");
    }

    /** The given member with a ring that crosses itself; built, because the service has no invalid geometry. */
    public static String withInvalidGeometry(String member) {
        return COORDINATES
                .matcher(member)
                .replaceFirst("<gml:posList>389600 5818800 389640 5818840 389640 5818800 389600 5818840 389600 5818800"
                        + "</gml:posList>");
    }

    /** A page with the given members, which may be none. */
    public static String page(int numberMatched, List<String> members) {
        return WfsFixtures.page(load(THREE_BUILDINGS), String.valueOf(numberMatched), members);
    }

    /**
     * Answers the GetFeature requests of the layer with the page that {@code STARTINDEX} and {@code COUNT} ask for;
     * HTTP 404 for another layer. The members are served in the given order.
     */
    public static Function<StubRequest, StubResponse> serving(List<String> members) {
        return request -> TYPE_NAME.equals(request.parameter("TYPENAMES"))
                ? StubResponse.ok(page(members.size(), requestedMembers(request, members)))
                : StubResponse.status(404, "unexpected layer");
    }

    /** Like {@link #serving(List)}, but every page after the first one is answered with HTTP 500. */
    public static Function<StubRequest, StubResponse> servingOnlyTheFirstPage(List<String> members) {
        return request -> request.startIndex() == 0
                ? serving(members).apply(request)
                : StubResponse.status(500, "Internal Server Error");
    }

    private static List<String> requestedMembers(StubRequest request, List<String> members) {
        int start = Math.min(request.startIndex(), members.size());
        int end = Math.min(start + Integer.parseInt(request.parameter("COUNT")), members.size());
        return members.subList(start, end);
    }

    /** The complete line of the attribute element. */
    private static String elementOf(String member, String attribute) {
        return member.lines()
                        .filter(line -> line.contains("<" + PREFIX + attribute + ">"))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("member without " + attribute))
                + "\n";
    }

    private static String geometryOf(String member) {
        Matcher matcher = GEOMETRY.matcher(member);
        if (!matcher.find()) {
            throw new IllegalArgumentException("member without geometry");
        }
        return matcher.group();
    }
}
