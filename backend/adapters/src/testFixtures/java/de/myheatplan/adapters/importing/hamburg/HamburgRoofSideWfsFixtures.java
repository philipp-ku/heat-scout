package de.myheatplan.adapters.importing.hamburg;

import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.CLASS_2;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.withValue;

import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import java.util.List;
import java.util.function.Function;

/**
 * Test support: short responses of the roof side layer of the Hamburg solar potential WFS (DS-HH-06, #192). The members
 * are built, not recorded; all ids and numbers are invented. Single attributes are changed with {@link
 * HamburgSolarPotentialWfsFixtures#withValue} and {@link HamburgSolarPotentialWfsFixtures#withoutValue}. Not production
 * code.
 */
public final class HamburgRoofSideWfsFixtures {

    public static final String TYPE_NAME = "de.hh.up:dachseiten";

    private HamburgRoofSideWfsFixtures() {}

    /**
     * A suitable side of the building with 5.5 kWp, facing south (180°) with a slope of 35°, without a mounting frame.
     * It yields 900 kWh per kWp; the 950 with a frame do not apply.
     */
    public static String roofSide(String buildingId) {
        return "  <wfs:member>\n"
                + "    <" + TYPE_NAME + " xmlns:de.hh.up=\"https://registry.gdi-de.org/id/de.hh.up\">\n"
                + element("buildingid", buildingId)
                + element("eignung", CLASS_2)
                + element("power", "5.5")
                + element("aspect", "180.0")
                + element("slope", "35.0")
                + element("aufstd", "0")
                + element("ertkwp_k", "900.0")
                + element("ertkwp_ka", "950.0")
                + "    </" + TYPE_NAME + ">\n"
                + "  </wfs:member>\n";
    }

    /** Like {@link #roofSide(String)} with another power, yield without a frame, slope and direction. */
    public static String roofSide(String buildingId, String power, String yield, String slope, String aspect) {
        String side = withValue(withValue(roofSide(buildingId), "power", power), "ertkwp_k", yield);
        return withValue(withValue(side, "slope", slope), "aspect", aspect);
    }

    /** A flat side of 2° with a mounting frame, so that it yields 950 kWh per kWp, and the given power. */
    public static String flatRoofSide(String buildingId, String power) {
        return withValue(roofSide(buildingId, power, "900.0", "2.0", "77.0"), "aufstd", "1");
    }

    /** Answers the hits and the GetFeature request of the layer with the given members and their number. */
    public static Function<StubRequest, StubResponse> serving(List<String> members) {
        return serving(members, members.size());
    }

    /** Like {@link #serving(List)}, but the hits response announces the given number. */
    public static Function<StubRequest, StubResponse> serving(List<String> members, int announced) {
        return HamburgSolarPotentialWfsFixtures.servingLayer(TYPE_NAME, members, announced);
    }

    /** Like {@link #serving(List)}, but the GetFeature request is answered with HTTP 500. */
    public static Function<StubRequest, StubResponse> servingOnlyTheHits(List<String> members) {
        return HamburgSolarPotentialWfsFixtures.withFailingFeatures(serving(members));
    }

    /** Answers the requests of the roof side layer with the first and all others with the second responder. */
    public static Function<StubRequest, StubResponse> bothLayers(
            Function<StubRequest, StubResponse> roofSides, Function<StubRequest, StubResponse> buildings) {
        return request -> (TYPE_NAME.equals(request.parameter("TYPENAMES")) ? roofSides : buildings).apply(request);
    }

    private static String element(String name, String text) {
        return "      <de.hh.up:" + name + ">" + text + "</de.hh.up:" + name + ">\n";
    }
}
