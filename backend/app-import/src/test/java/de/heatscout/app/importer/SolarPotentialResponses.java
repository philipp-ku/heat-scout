package de.heatscout.app.importer;

import de.heatscout.adapters.importing.berlin.BerlinSolarPotentialWfsFixtures;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubResponse;
import java.util.List;
import java.util.function.Function;

/** Test support: a small Berlin solar layer (DS-BER-04) and the areas an import stores from it (#146). */
final class SolarPotentialResponses {

    private static final String LINK =
            "https://solarrechner.berlin.de/solarrechner?g=52.50461641553436,%2013.611919809608327";

    /**
     * Every area of {@link #responder()} as {@code city|key|kind|area|modules|power|monument|link}, sorted; a missing
     * value is {@code -}.
     */
    static final List<String> EXPECTED_AREAS = List.of(
            "BERLIN|101|SOLAR_POTENTIAL|252|100|40|false|" + LINK,
            "BERLIN|102|SOLAR_POTENTIAL|6|0|0|false|" + LINK,
            "BERLIN|103|SOLAR_POTENTIAL|-|-|-|true|" + LINK,
            "BERLIN|104|SOLAR_POTENTIAL|252|100|40|-|-",
            "BERLIN|105|SOLAR_POTENTIAL|252|100|40|false|" + LINK);

    private static final List<String> MEMBERS = List.of(
            BerlinSolarPotentialWfsFixtures.member("101"),
            withValues(BerlinSolarPotentialWfsFixtures.member("102"), "6.0", "0", "0.0"),
            BerlinSolarPotentialWfsFixtures.withValue(
                    withValues(BerlinSolarPotentialWfsFixtures.member("103"), "2.8", "-1", "-0.4"),
                    "ist_denkmal",
                    "true"),
            BerlinSolarPotentialWfsFixtures.withValue(
                    BerlinSolarPotentialWfsFixtures.withoutValue(
                            BerlinSolarPotentialWfsFixtures.member("104"), "ist_denkmal"),
                    "solarrechner_link",
                    "https://example.org/"),
            BerlinSolarPotentialWfsFixtures.member("105"));

    private SolarPotentialResponses() {}

    /** Serves a normal building, one with 0 modules, one with -1 module, one without flag and calculator, a normal one. */
    static Function<StubRequest, StubResponse> responder() {
        return BerlinSolarPotentialWfsFixtures.serving(MEMBERS);
    }

    /** Like {@link #responder()}, but every page after the first one is answered with HTTP 500. */
    static Function<StubRequest, StubResponse> responderFailingAfterTheFirstPage() {
        return BerlinSolarPotentialWfsFixtures.servingOnlyTheFirstPage(MEMBERS);
    }

    /** Serves only three of the five buildings, i.e. fewer than 80 %. */
    static Function<StubRequest, StubResponse> responderWithThreeBuildings() {
        return BerlinSolarPotentialWfsFixtures.serving(MEMBERS.subList(0, 3));
    }

    private static String withValues(String member, String area, String modules, String power) {
        String withArea = BerlinSolarPotentialWfsFixtures.withValue(member, "geeignete_flaeche", area);
        String withModules = BerlinSolarPotentialWfsFixtures.withValue(withArea, "anzahl_standardmodule", modules);
        return BerlinSolarPotentialWfsFixtures.withValue(withModules, "potenzielle_leistung", power);
    }
}
