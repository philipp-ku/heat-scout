package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import java.util.List;
import java.util.function.Function;

/** Test support: a small layer of the Hamburg heating mix (DS-HH-01) and the areas an import stores (#110). */
final class HeatingMixResponses {

    /**
     * Every area of {@link #responder()} as {@code city|key|kind|heat network|electric|biogenic|fossil|unknown}, sorted;
     * a missing share is {@code -}.
     */
    static final List<String> EXPECTED_AREAS = List.of(
            "HAMBURG|BG00001|HEATING_MIX|35|21|4|30|10",
            "HAMBURG|BG00002|HEATING_MIX|0|0|0|0|100",
            "HAMBURG|BG00003|HEATING_MIX|-|-|-|-|-",
            "HAMBURG|BG02923|HEATING_MIX|-|-|-|-|-",
            "HAMBURG|BG17503|HEATING_MIX|0|21|0|78|1");

    private static final List<String> MEMBERS = List.of(
            HamburgHeatingMixWfsFixtures.member("BG17503", "0", "21", "0", "78", "1"),
            HamburgHeatingMixWfsFixtures.member("BG00001", "35", "21", "4", "30", "10"),
            HamburgHeatingMixWfsFixtures.member("BG00002", "0", "0", "0", "0", "100"),
            HamburgHeatingMixWfsFixtures.member("BG00003", "0", "21", "0", "77", "1"),
            HamburgHeatingMixWfsFixtures.memberWithoutShares("BG02923"));

    private HeatingMixResponses() {}

    /** Serves five areas: two with several shares, one only unknown, one with the sum 99 and one without shares. */
    static Function<StubRequest, StubResponse> responder() {
        return HamburgHeatingMixWfsFixtures.serving(MEMBERS);
    }

    /** Like {@link #responder()}, but the request for the features is answered with HTTP 500. */
    static Function<StubRequest, StubResponse> responderWithFailingFeatures() {
        return request ->
                HamburgWfsFixtures.isHits(request) ? responder().apply(request) : StubResponse.status(500, "");
    }

    /** Serves only the first three of the five areas. */
    static Function<StubRequest, StubResponse> responderWithThreeOfFiveAreas() {
        return HamburgHeatingMixWfsFixtures.serving(MEMBERS.subList(0, 3));
    }
}
