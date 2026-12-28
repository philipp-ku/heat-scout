package de.myheatplan.adapters.importing.hamburg;

import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.BOROUGHS;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.BOROUGH_TYPE_NAME;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.boroughCollection;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.boroughHits;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.boroughMember;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.boroughMembers;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.isHits;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.load;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.withValue;
import static de.myheatplan.adapters.importing.hamburg.HamburgAddressWfsFixtures.withoutElement;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.entry;

import de.myheatplan.adapters.importing.wfs.WfsStubServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Unit test of the Hamburg borough names (#70, decision 4 as amended): the names of the 7 Bezirke are loaded in every
 * run from {@code dog:Regierungsbezirke} of {@code HH_WFS_DOG} (DS-HH-05), code {@code dog:regierungsbezirk} and name
 * {@code iso19112:geographicIdentifier}, against a local stub serving the recorded response. An incomplete or
 * inconsistent response fails the run with a {@link HeatSupplySourceException} that names no value.
 */
class HamburgBoroughNamesTest {

    private static final String NAME = "iso19112:geographicIdentifier";
    private static final String CODE = "dog:regierungsbezirk";

    @TempDir
    private Path downloadDirectory;

    private WfsStubServer stub;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    @Test
    void given_the_recorded_boroughs_when_loaded_then_all_seven_codes_and_names_are_returned_exactly() {
        Map<String, String> names =
                boroughNamesServing(load(BOROUGHS), boroughHits("7")).load();

        assertThat(names)
                .containsOnly(
                        entry("1", "Hamburg-Mitte"),
                        entry("2", "Altona"),
                        entry("3", "Eimsbüttel"),
                        entry("4", "Hamburg-Nord"),
                        entry("5", "Wandsbek"),
                        entry("6", "Bergedorf"),
                        entry("7", "Hamburg-Harburg"));
    }

    @Test
    void given_the_constants_when_loading_then_both_requests_send_the_borough_type_name_and_the_two_property_names() {
        boroughNamesServing(load(BOROUGHS), boroughHits("7")).load();

        assertThat(HamburgBoroughNames.TYPE_NAME).isEqualTo(BOROUGH_TYPE_NAME);
        assertThat(stub.requests()).hasSize(2);
        assertThat(stub.requests())
                .extracting(HamburgAddressWfsFixtures::isHits)
                .containsExactly(true, false);
        assertThat(stub.requests()).allSatisfy(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo("dog:Regierungsbezirke");
            assertThat(request.parameter("PROPERTYNAME"))
                    .isEqualTo("iso19112:geographicIdentifier,dog:regierungsbezirk");
        });
    }

    @Test
    void given_a_successful_load_when_it_returns_then_the_temp_file_is_deleted() {
        boroughNamesServing(load(BOROUGHS), boroughHits("7")).load();

        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"6", "8"})
    void given_hits_that_differ_from_the_parsed_count_when_loaded_then_it_fails_without_names(String numberMatched) {
        HamburgBoroughNames boroughNames = boroughNamesServing(load(BOROUGHS), boroughHits(numberMatched));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(boroughNames::load)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("Hamburg-Mitte", "Altona"));
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_an_empty_response_when_loaded_then_it_fails() {
        HamburgBoroughNames boroughNames = boroughNamesServing(boroughCollection(List.of()), boroughHits("0"));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(boroughNames::load);
    }

    @Test
    void given_a_borough_without_name_when_loaded_then_it_fails() {
        assertLoadFailsWith(withoutElement(boroughMember("2"), NAME));
    }

    @Test
    void given_a_borough_with_a_blank_name_when_loaded_then_it_fails() {
        assertLoadFailsWith(withValue(boroughMember("2"), NAME, "  "));
    }

    @Test
    void given_a_borough_without_code_when_loaded_then_it_fails() {
        assertLoadFailsWith(withoutElement(boroughMember("2"), CODE));
    }

    @Test
    void given_a_borough_with_a_blank_code_when_loaded_then_it_fails() {
        assertLoadFailsWith(withValue(boroughMember("2"), CODE, " "));
    }

    @Test
    void given_a_code_that_appears_twice_when_loaded_then_it_fails_without_the_names() {
        HamburgBoroughNames boroughNames = boroughNamesServing(
                boroughCollection(membersWithChangedSecond(withValue(boroughMember("2"), CODE, "1"))),
                boroughHits("7"));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(boroughNames::load)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("Hamburg-Mitte", "Altona"));
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_http_500_on_the_feature_request_when_loaded_then_it_fails_and_the_temp_file_is_deleted() {
        HamburgBoroughNames boroughNames = boroughNamesFor(request -> isHits(request)
                ? StubResponse.ok(boroughHits("7"))
                : StubResponse.status(500, "Internal Server Error"));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(boroughNames::load)
                .withMessageContaining("500");
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    @Test
    void given_http_500_on_the_hits_request_when_loaded_then_it_fails() {
        HamburgBoroughNames boroughNames = boroughNamesFor(request -> StubResponse.status(500, ""));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(boroughNames::load)
                .withMessageContaining("500");
    }

    @Test
    void given_a_null_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HamburgBoroughNames(null));
    }

    // --- helpers ---

    /** Loads the 7 recorded boroughs with the second one replaced and fails. */
    private void assertLoadFailsWith(String changedSecondMember) {
        HamburgBoroughNames boroughNames =
                boroughNamesServing(boroughCollection(membersWithChangedSecond(changedSecondMember)), boroughHits("7"));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(boroughNames::load);
        assertThat(filesIn(downloadDirectory)).isEmpty();
    }

    private static List<String> membersWithChangedSecond(String member) {
        List<String> members = new ArrayList<>(boroughMembers());
        assertThat(members).as("precondition: 7 recorded boroughs").hasSize(7);
        members.set(1, member);
        return members;
    }

    private HamburgBoroughNames boroughNamesServing(String featureBody, String hitsBody) {
        return boroughNamesFor(request -> isHits(request) ? StubResponse.ok(hitsBody) : StubResponse.ok(featureBody));
    }

    private HamburgBoroughNames boroughNamesFor(Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        HamburgWfsClient client = new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), Duration.ofSeconds(5), downloadDirectory),
                WfsStubServer.httpClient(),
                HamburgBoroughNames.TYPE_NAME,
                HamburgBoroughNames.PROPERTY_NAMES);
        return new HamburgBoroughNames(client);
    }

    private static List<Path> filesIn(Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            return files.toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
