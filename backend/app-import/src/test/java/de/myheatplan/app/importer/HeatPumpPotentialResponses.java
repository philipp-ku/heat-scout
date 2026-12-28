package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.hamburg.HamburgHeatPumpPotentialWfsFixtures;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import java.util.List;
import java.util.function.Function;

/** Test support: a small Hamburg heat pump potential WFS (DS-HH-03) and the areas an import stores from it (#102). */
final class HeatPumpPotentialResponses {

    /** Every area of {@link #responder()} as {@code city|key|kind|share}, sorted; a missing share is {@code -}. */
    static final List<String> EXPECTED_AREAS = List.of(
            "HAMBURG|1124|HEAT_PUMP_AIR_SOURCE|7",
            "HAMBURG|1124|HEAT_PUMP_GROUND_SOURCE|-",
            "HAMBURG|4995|HEAT_PUMP_AIR_SOURCE|100",
            "HAMBURG|4995|HEAT_PUMP_GROUND_SOURCE|0",
            "HAMBURG|9818|HEAT_PUMP_AIR_SOURCE|45",
            "HAMBURG|9818|HEAT_PUMP_GROUND_SOURCE|62");

    private HeatPumpPotentialResponses() {}

    /** Serves three areas per layer with the same keys: values, 0 and an absent value in the ground source layer. */
    static Function<StubRequest, StubResponse> responder() {
        return HamburgHeatPumpPotentialWfsFixtures.serving(
                List.of(
                        HamburgHeatPumpPotentialWfsFixtures.groundSourceMember("9818", "62"),
                        HamburgHeatPumpPotentialWfsFixtures.groundSourceMember("4995", "0"),
                        HamburgHeatPumpPotentialWfsFixtures.groundSourceMemberWithoutShare("1124")),
                List.of(
                        HamburgHeatPumpPotentialWfsFixtures.airSourceMember("9818", "45"),
                        HamburgHeatPumpPotentialWfsFixtures.airSourceMember("4995", "100"),
                        HamburgHeatPumpPotentialWfsFixtures.airSourceMember("1124", "7")));
    }

    /** Like {@link #responder()}, but every request for the air source layer is answered with HTTP 500. */
    static Function<StubRequest, StubResponse> responderWithFailingAirSourceLayer() {
        return request ->
                HamburgHeatPumpPotentialWfsFixtures.AIR_SOURCE_TYPE_NAME.equals(request.parameter("TYPENAMES"))
                        ? StubResponse.status(500, "")
                        : responder().apply(request);
    }
}
