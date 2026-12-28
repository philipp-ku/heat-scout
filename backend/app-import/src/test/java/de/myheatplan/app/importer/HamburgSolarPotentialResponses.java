package de.myheatplan.app.importer;

import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.EASTING;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.linkOf;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.member;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.memberThatIsNoBuilding;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.memberWithoutSuitableRoof;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.withValue;

import de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import java.util.List;
import java.util.function.Function;

/** Test support: a small Hamburg solar layer (DS-HH-06) and the areas an import stores from it (#159). */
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
     * power, a second polygon of the first building and one with a link to another site.
     */
    static Function<StubRequest, StubResponse> responder() {
        return HamburgSolarPotentialWfsFixtures.serving(MEMBERS);
    }

    /** Announces all buildings, but the request for them is answered with HTTP 500. */
    static Function<StubRequest, StubResponse> failingResponder() {
        return HamburgSolarPotentialWfsFixtures.servingOnlyTheHits(MEMBERS);
    }

    /** Serves only four of the six buildings, i.e. fewer than 80 %. */
    static Function<StubRequest, StubResponse> responderWithFourBuildings() {
        return HamburgSolarPotentialWfsFixtures.serving(MEMBERS.subList(0, 4));
    }
}
