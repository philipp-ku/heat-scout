package de.heatscout.adapters.importing.berlin;

import de.heatscout.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.heatscout.adapters.importing.wfs.WfsXml;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test support: loads the recorded responses of the Berlin building layers (DS-BER-01) from {@code
 * src/testFixtures/resources/.../berlin/building-wfs/}, derives members with other block keys, values and geometries
 * from them and answers the paged requests of {@link BerlinWfsClient}. Not production code.
 */
public final class BerlinBuildingWfsFixtures {

    public static final String TYPE_NAME_BUILDING_TYPE = "waermeplanung:br_gebaeudetyp";
    public static final String TYPE_NAME_BUILDING_AGE = "waermeplanung:bs_baualter";

    /** Recorded blocks 005643 (NWG), 051090 (NWG, with a hole) and 103611 (NWG, two polygons). */
    public static final String TYPE_THREE_BLOCKS = "br_gebaeudetyp-three-blocks.xml";

    /** Recorded blocks 005643 (keine Wohngebäude), 048039 (vor1919) and 188630 (2001-2010, two polygons). */
    public static final String AGE_THREE_BLOCKS = "bs_baualter-three-blocks.xml";

    /** Block with one small polygon that occurs in both recorded responses; template of the derived members. */
    private static final String TEMPLATE_BLOCK = "005643";

    private static final Pattern GEOMETRY = Pattern.compile("(?s) *<waermeplanung:geom>.*?</waermeplanung:geom>\n");
    private static final Pattern COORDINATES = Pattern.compile("<gml:posList>[^<]*</gml:posList>");

    /** Recorded geometries: a polygon with a hole and two polygons. */
    public static final String GEOMETRY_WITH_HOLE = geometryOf(recordedMember(TYPE_THREE_BLOCKS, "051090"));

    public static final String MULTIPART_GEOMETRY = geometryOf(recordedMember(TYPE_THREE_BLOCKS, "103611"));

    /** Built, because the service has no invalid geometry: a ring that crosses itself. */
    public static final String INVALID_GEOMETRY = COORDINATES
            .matcher(geometryOf(recordedMember(TYPE_THREE_BLOCKS, TEMPLATE_BLOCK)))
            .replaceFirst("<gml:posList>389600 5818800 389640 5818840 389640 5818800 389600 5818840 389600 5818800"
                    + "</gml:posList>");

    /** Validation message of {@link #INVALID_GEOMETRY}. */
    public static final String SELF_INTERSECTION = "Self-intersection";

    private BerlinBuildingWfsFixtures() {}

    public static String load(String fileName) {
        try (InputStream in = BerlinBuildingWfsFixtures.class.getResourceAsStream("building-wfs/" + fileName)) {
            if (in == null) {
                throw new IllegalStateException("missing test resource building-wfs/" + fileName);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A block of the layer {@code br_gebaeudetyp} with the given text as {@code hauptgebaeudetyp}. */
    public static String typeMember(String blockKey, String value) {
        return member(TYPE_THREE_BLOCKS, blockKey, valueElement("hauptgebaeudetyp", value));
    }

    /** A block of the layer {@code br_gebaeudetyp} whose value element is absent. */
    public static String typeMemberWithoutValue(String blockKey) {
        return member(TYPE_THREE_BLOCKS, blockKey, "");
    }

    /** A block of the layer {@code bs_baualter} with the given text as {@code ueberwiegendes_bj}. */
    public static String ageMember(String blockKey, String value) {
        return member(AGE_THREE_BLOCKS, blockKey, valueElement("ueberwiegendes_bj", value));
    }

    /** A block of the layer {@code bs_baualter} whose value element is absent. */
    public static String ageMemberWithoutValue(String blockKey) {
        return member(AGE_THREE_BLOCKS, blockKey, "");
    }

    /** The given member with another geometry element. */
    public static String withGeometry(String member, String geometry) {
        return WfsXml.replaceOnce(member, geometryOf(member), geometry);
    }

    /** The given member without its geometry element. */
    public static String withoutGeometry(String member) {
        return withGeometry(member, "");
    }

    /** A page of the layer {@code br_gebaeudetyp} with the given members, which may be none. */
    public static String typePage(int numberMatched, List<String> members) {
        return WfsFixtures.page(load(TYPE_THREE_BLOCKS), String.valueOf(numberMatched), members);
    }

    /** A page of the layer {@code bs_baualter} with the given members, which may be none. */
    public static String agePage(int numberMatched, List<String> members) {
        return WfsFixtures.page(load(AGE_THREE_BLOCKS), String.valueOf(numberMatched), members);
    }

    /**
     * Answers the GetFeature requests of both layers with the page that {@code STARTINDEX} and {@code COUNT} ask for.
     * The members are served in the given order.
     */
    public static Function<StubRequest, StubResponse> serving(List<String> typeMembers, List<String> ageMembers) {
        return request -> StubResponse.ok(
                isTypeLayer(request)
                        ? typePage(typeMembers.size(), requestedMembers(request, typeMembers))
                        : agePage(ageMembers.size(), requestedMembers(request, ageMembers)));
    }

    private static boolean isTypeLayer(StubRequest request) {
        String typeName = request.parameter("TYPENAMES");
        if (!TYPE_NAME_BUILDING_TYPE.equals(typeName) && !TYPE_NAME_BUILDING_AGE.equals(typeName)) {
            throw new IllegalArgumentException("unexpected layer " + typeName);
        }
        return TYPE_NAME_BUILDING_TYPE.equals(typeName);
    }

    private static List<String> requestedMembers(StubRequest request, List<String> members) {
        int start = Math.min(request.startIndex(), members.size());
        int end = Math.min(start + Integer.parseInt(request.parameter("COUNT")), members.size());
        return members.subList(start, end);
    }

    private static String member(String fileName, String blockKey, String valueElement) {
        String template = recordedMember(fileName, TEMPLATE_BLOCK);
        String recordedValue = template.lines()
                .filter(line -> line.contains("<waermeplanung:hauptgebaeudetyp>")
                        || line.contains("<waermeplanung:ueberwiegendes_bj>"))
                .findFirst()
                .orElseThrow();
        return WfsXml.replaceOnce(template, recordedValue + "\n", valueElement).replace(TEMPLATE_BLOCK, blockKey);
    }

    private static String valueElement(String attribute, String value) {
        return "      <waermeplanung:" + attribute + ">" + value + "</waermeplanung:" + attribute + ">\n";
    }

    private static String recordedMember(String fileName, String blockKey) {
        return WfsXml.members(load(fileName)).stream()
                .filter(member -> member.contains("<waermeplanung:blocknr>" + blockKey + "</waermeplanung:blocknr>"))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no block " + blockKey + " in " + fileName));
    }

    private static String geometryOf(String member) {
        Matcher matcher = GEOMETRY.matcher(member);
        if (!matcher.find()) {
            throw new IllegalArgumentException("member without geometry");
        }
        return matcher.group();
    }
}
