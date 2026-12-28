package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.berlin.BerlinBuildingWfsFixtures;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import java.util.List;
import java.util.function.Function;

/** Test support: small Berlin building layers (DS-BER-01) and the areas an import stores from them (#103). */
final class BuildingResponses {

    /** Every area of {@link #responder()} as {@code city|key|kind|value}, sorted; a missing value is {@code -}. */
    static final List<String> EXPECTED_AREAS = List.of(
            "BERLIN|001001|BUILDING_AGE|NO_RESIDENTIAL_BUILDINGS",
            "BERLIN|001001|BUILDING_TYPE|NON_RESIDENTIAL_BUILDING",
            "BERLIN|001002|BUILDING_AGE|-",
            "BERLIN|001002|BUILDING_TYPE|APARTMENT_BUILDING",
            "BERLIN|001003|BUILDING_TYPE|-",
            "BERLIN|001004|BUILDING_AGE|FROM_1949_TO_1978",
            "BERLIN|001005|BUILDING_AGE|MIXED");

    private BuildingResponses() {}

    /**
     * Serves three blocks of the type layer and four of the age layer: two blocks occur in both layers, the others in
     * only one of them; each layer has one block with an absent value.
     */
    static Function<StubRequest, StubResponse> responder() {
        return BerlinBuildingWfsFixtures.serving(
                List.of(
                        BerlinBuildingWfsFixtures.typeMember("001001", "NWG"),
                        BerlinBuildingWfsFixtures.typeMember("001002", "MFH"),
                        BerlinBuildingWfsFixtures.typeMemberWithoutValue("001003")),
                List.of(
                        BerlinBuildingWfsFixtures.ageMember("001001", "keine Wohngebäude"),
                        BerlinBuildingWfsFixtures.ageMemberWithoutValue("001002"),
                        BerlinBuildingWfsFixtures.ageMember("001004", "1949-1978"),
                        BerlinBuildingWfsFixtures.ageMember("001005", "Gemischte Wohnbebauung diverser Baujahre")));
    }

    /** Like {@link #responder()}, but every request for the age layer is answered with HTTP 500. */
    static Function<StubRequest, StubResponse> responderWithFailingAgeLayer() {
        return request -> BerlinBuildingWfsFixtures.TYPE_NAME_BUILDING_AGE.equals(request.parameter("TYPENAMES"))
                ? StubResponse.status(500, "")
                : responder().apply(request);
    }
}
