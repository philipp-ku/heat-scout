package de.myheatplan.app.importer;

import de.myheatplan.adapters.importing.berlin.BerlinGroundSourceYieldWfsFixtures;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

/** Test support: a small Berlin ground-source yield layer (DS-BER-05) and the areas an import stores (#144). */
final class GroundSourceYieldResponses {

    static final String UNLISTED_VALUE = ">= 30 - 35";

    /** Every area of {@link #responder()} as {@code city|key|kind|class|depth|hours}; a missing class is {@code -}. */
    static final List<String> EXPECTED_AREAS = List.of(
            "BERLIN|5|GROUND_SOURCE_YIELD|FROM_30_TO_35|100|2400",
            "BERLIN|27|GROUND_SOURCE_YIELD|FROM_35_TO_40|100|2400",
            "BERLIN|93|GROUND_SOURCE_YIELD|UP_TO_25|100|2400",
            "BERLIN|128|GROUND_SOURCE_YIELD|FROM_25_TO_30|100|2400",
            "BERLIN|375|GROUND_SOURCE_YIELD|FROM_30_TO_35|100|2400",
            "BERLIN|689|GROUND_SOURCE_YIELD|-|100|2400",
            "BERLIN|711|GROUND_SOURCE_YIELD|-|100|2400",
            "BERLIN|2001|GROUND_SOURCE_YIELD|-|100|2400");

    private static final List<String> RECORDED_AREAS = Stream.of("5", "27", "93", "128", "375", "689")
            .map(BerlinGroundSourceYieldWfsFixtures::recordedMember)
            .toList();

    private GroundSourceYieldResponses() {}

    /**
     * Serves the six recorded areas, of which 375 is invalid and 689 has no value, the water area and one with an
     * unlisted value.
     */
    static Function<StubRequest, StubResponse> responder() {
        List<String> members = Stream.concat(
                        RECORDED_AREAS.stream(),
                        Stream.of(
                                BerlinGroundSourceYieldWfsFixtures.waterMember(),
                                BerlinGroundSourceYieldWfsFixtures.member("2001", UNLISTED_VALUE)))
                .toList();
        return BerlinGroundSourceYieldWfsFixtures.serving(members);
    }

    /** Like {@link #responder()}, but every page after the first one is answered with HTTP 500. */
    static Function<StubRequest, StubResponse> responderWithFailingSecondPage() {
        return request -> request.startIndex() > 0
                ? StubResponse.status(500, "")
                : responder().apply(request);
    }

    /** Serves only the six recorded areas. */
    static Function<StubRequest, StubResponse> responderWithSixOfEightAreas() {
        return BerlinGroundSourceYieldWfsFixtures.serving(RECORDED_AREAS);
    }
}
