package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.berlin.BerlinGeothermalPermissionWfsFixtures;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

/** Test support: a small Berlin geothermal permission layer (DS-BER-03) and the areas an import stores (#113). */
final class GeothermalPermissionResponses {

    static final String UNLISTED_VALUE = "Erdwärmenutzung nicht zulässig";

    /** Every area of {@link #responder()} as {@code city|key|kind|value}, sorted; a missing value is {@code -}. */
    static final List<String> EXPECTED_AREAS = List.of(
            "BERLIN|7|GEOTHERMAL_PERMISSION|ALL_BOREHOLES_SUPERVISED_AND_MONITORED",
            "BERLIN|416|GEOTHERMAL_PERMISSION|FIRST_BOREHOLE_SUPERVISED",
            "BERLIN|604|GEOTHERMAL_PERMISSION|NOT_PERMITTED",
            "BERLIN|862|GEOTHERMAL_PERMISSION|WATER",
            "BERLIN|1314|GEOTHERMAL_PERMISSION|WATER",
            "BERLIN|1443|GEOTHERMAL_PERMISSION|NO_FURTHER_MEASURES",
            "BERLIN|2001|GEOTHERMAL_PERMISSION|-",
            "BERLIN|2002|GEOTHERMAL_PERMISSION|-");

    private static final List<String> RECORDED_AREAS = Stream.of("7", "416", "604", "862", "1314", "1443")
            .map(BerlinGeothermalPermissionWfsFixtures::recordedMember)
            .toList();

    private GeothermalPermissionResponses() {}

    /** Serves the six recorded areas, one with an unlisted value and one without a value. */
    static Function<StubRequest, StubResponse> responder() {
        List<String> members = Stream.concat(
                        RECORDED_AREAS.stream(),
                        Stream.of(
                                BerlinGeothermalPermissionWfsFixtures.member("2001", UNLISTED_VALUE),
                                BerlinGeothermalPermissionWfsFixtures.memberWithoutValue("2002")))
                .toList();
        return BerlinGeothermalPermissionWfsFixtures.serving(members);
    }

    /** Like {@link #responder()}, but every page after the first one is answered with HTTP 500. */
    static Function<StubRequest, StubResponse> responderWithFailingSecondPage() {
        return request -> request.startIndex() > 0
                ? StubResponse.status(500, "")
                : responder().apply(request);
    }

    /** Serves only the six recorded areas. */
    static Function<StubRequest, StubResponse> responderWithSixOfEightAreas() {
        return BerlinGeothermalPermissionWfsFixtures.serving(RECORDED_AREAS);
    }
}
