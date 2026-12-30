package de.myheatplan.app.importer;

import static de.myheatplan.adapters.importing.hamburg.HamburgRoofSideWfsFixtures.bothLayers;
import static de.myheatplan.adapters.importing.hamburg.HamburgRoofSideWfsFixtures.flatRoofSide;
import static de.myheatplan.adapters.importing.hamburg.HamburgRoofSideWfsFixtures.roofSide;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.EASTING;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.linkOf;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.member;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.memberThatIsNoBuilding;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.memberWithoutSuitableRoof;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.withValue;

import de.myheatplan.adapters.importing.hamburg.HamburgRoofSideWfsFixtures;
import de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import java.util.List;
import java.util.function.Function;

/** Test support: small Hamburg solar layers (DS-HH-06) and what an import stores from them (#159, #192). */
final class HamburgSolarPotentialResponses {

    /**
     * Every area of {@link #responder()} as {@code city|key|kind|area|power|monument|link}, sorted, followed by {@code
     * |note} if there is one; any other missing value is {@code -}.
     */
    static final List<String> EXPECTED_AREAS = List.of(
            "HAMBURG|5001|SOLAR_POTENTIAL|80|12.5|-|" + linkOf("5001"),
            "HAMBURG|5001-2|SOLAR_POTENTIAL|80|12.5|-|" + linkOf("5001"),
            "HAMBURG|5002|SOLAR_POTENTIAL|9.5|0|-|-",
            "HAMBURG|5003|SOLAR_POTENTIAL|-|-|-|-",
            "HAMBURG|5004|SOLAR_POTENTIAL|-|12.5|-|" + linkOf("5004") + "|AREA_CONTRADICTS_POWER",
            "HAMBURG|5005|SOLAR_POTENTIAL|80|12.5|-|-");

    /**
     * Every roof side of {@link #responder()} as {@code key|position|power|yield|slope|direction}, sorted; a flat side
     * has the direction {@code -}.
     */
    static final List<String> EXPECTED_ROOF_SIDES = List.of(
            "5001|0|5.5|900|35|180",
            "5001|1|3|950|2|-",
            "5001-2|0|5.5|900|35|180",
            "5001-2|1|3|950|2|-",
            "5005|0|5.5|950|35|0");

    private static final List<String> ROOF_SIDES = List.of(
            flatRoofSide("5001", "3.0"),
            roofSide("5004"),
            roofSide("5002"),
            withValue(withValue(roofSide("5005"), "aufstd", "1"), "aspect", "360.0"),
            roofSide("5001"),
            withValue(roofSide("5004"), "aspect", "400.0"));

    private static final List<String> MEMBERS = List.of(
            member("5001"),
            memberWithoutSuitableRoof("5002", "9.5"),
            memberThatIsNoBuilding("5003"),
            withValue(member("5004"), "pvarea", "0.0"),
            member("5001", EASTING + 50),
            withValue(member("5005"), "calcurl_pv", "https://example.org/"));

    private HamburgSolarPotentialResponses() {}

    /**
     * Serves a normal building, one without a suitable roof, one that is no building, one whose area contradicts the
     * power, a second polygon of the first building and one with a link to another site. The first building has two roof
     * sides, the one with the other link one, the one without a suitable roof one that must be ignored, and the one with
     * the contradiction a side with an impossible direction.
     */
    static Function<StubRequest, StubResponse> responder() {
        return withRoofSides(HamburgSolarPotentialWfsFixtures.serving(MEMBERS));
    }

    /** Announces all buildings, but the request for them is answered with HTTP 500. */
    static Function<StubRequest, StubResponse> failingResponder() {
        return withRoofSides(HamburgSolarPotentialWfsFixtures.servingOnlyTheHits(MEMBERS));
    }

    /** Serves only four of the six buildings, i.e. fewer than 80 %. */
    static Function<StubRequest, StubResponse> responderWithFourBuildings() {
        return withRoofSides(HamburgSolarPotentialWfsFixtures.serving(MEMBERS.subList(0, 4)));
    }

    /** Serves all buildings, but announces one roof side more than it serves. */
    static Function<StubRequest, StubResponse> responderWithIncompleteRoofSides() {
        return bothLayers(
                HamburgRoofSideWfsFixtures.serving(ROOF_SIDES, ROOF_SIDES.size() + 1),
                HamburgSolarPotentialWfsFixtures.serving(MEMBERS));
    }

    private static Function<StubRequest, StubResponse> withRoofSides(Function<StubRequest, StubResponse> buildings) {
        return bothLayers(HamburgRoofSideWfsFixtures.serving(ROOF_SIDES), buildings);
    }
}
