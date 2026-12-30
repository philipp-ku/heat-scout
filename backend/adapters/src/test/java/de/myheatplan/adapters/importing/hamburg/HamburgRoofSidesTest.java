package de.myheatplan.adapters.importing.hamburg;

import static de.myheatplan.adapters.importing.hamburg.HamburgRoofSideWfsFixtures.flatRoofSide;
import static de.myheatplan.adapters.importing.hamburg.HamburgRoofSideWfsFixtures.roofSide;
import static de.myheatplan.adapters.importing.hamburg.HamburgRoofSideWfsFixtures.serving;
import static de.myheatplan.adapters.importing.hamburg.HamburgRoofSideWfsFixtures.servingOnlyTheHits;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.CLASS_6;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.withValue;
import static de.myheatplan.adapters.importing.hamburg.HamburgSolarPotentialWfsFixtures.withoutValue;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.adapters.importing.hamburg.HamburgRoofSides.RoofSidesByBuilding;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.adapters.importing.wfs.WfsStubServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.SourceAnomaly;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Reads the roof sides of the Hamburg buildings against a local stub (#192, US-308, DS-HH-06, ADR-0017). How single
 * values are mapped is covered by {@link HamburgRoofSideMapperTest}.
 */
class HamburgRoofSidesTest {

    private static final List<String> PROPERTY_NAMES = List.of(
            "de.hh.up:buildingid",
            "de.hh.up:eignung",
            "de.hh.up:power",
            "de.hh.up:aspect",
            "de.hh.up:slope",
            "de.hh.up:aufstd",
            "de.hh.up:ertkwp_k",
            "de.hh.up:ertkwp_ka");
    private static final RoofSide SOUTH_SIDE = new RoofSide(5.5, 900.0, 35.0, Optional.of(180.0));

    @TempDir
    private Path downloadDirectory;

    private WfsStubServer stub;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    // --- criteria 1 and 2: the request has no geometry ---

    @Test
    void given_the_constants_then_they_name_the_layer_and_its_attributes_without_the_geometry() {
        assertThat(HamburgRoofSides.TYPE_NAME).isEqualTo("de.hh.up:dachseiten");
        assertThat(HamburgRoofSides.PROPERTY_NAMES).containsExactlyElementsOf(PROPERTY_NAMES);
    }

    @Test
    void given_a_read_when_it_runs_then_only_the_needed_properties_are_requested_and_no_file_is_left() {
        roofSidesServing(List.of(roofSide("5001"))).read();

        assertThat(stub.requests())
                .extracting(HamburgSolarPotentialWfsFixtures::isHits)
                .containsExactly(true, false);
        assertThat(stub.requests()).allSatisfy(request -> {
            assertThat(request.parameter("TYPENAMES")).isEqualTo("de.hh.up:dachseiten");
            assertThat(request.parameter("PROPERTYNAME")).isEqualTo(String.join(",", PROPERTY_NAMES));
        });
        assertThat(downloadDirectory).isEmptyDirectory();
    }

    // --- criteria 1 to 4: the sides of each building ---

    @Test
    void given_sides_of_several_buildings_in_mixed_order_when_read_then_each_building_has_its_own_sides() {
        RoofSidesByBuilding sides = roofSidesServing(List.of(
                        roofSide("5001", "8.0", "910.0", "35.0", "90.0"),
                        roofSide("5002"),
                        flatRoofSide("5001", "3.0"),
                        roofSide("5001", "7.0", "880.0", "35.0", "270.0")))
                .read();

        assertThat(sides.of("5001"))
                .containsExactly(
                        new RoofSide(8.0, 910.0, 35.0, Optional.of(90.0)),
                        new RoofSide(7.0, 880.0, 35.0, Optional.of(270.0)),
                        new RoofSide(3.0, 950.0, 2.0, Optional.empty()));
        assertThat(sides.of("5002")).containsExactly(SOUTH_SIDE);
        assertThat(sides.anomalies()).isEmpty();
    }

    @Test
    void given_a_building_without_sides_or_with_unsuitable_ones_only_when_read_then_its_list_is_empty() {
        RoofSidesByBuilding sides = roofSidesServing(
                        List.of(roofSide("5001"), withValue(roofSide("5002"), "eignung", CLASS_6)))
                .read();

        assertThat(sides.of("5002")).isEmpty();
        assertThat(sides.of("5003")).isEmpty();
        assertThat(sides.anomalies()).isEmpty();
    }

    /** An unsuitable side has no part in the power of the building, so it does not remove the others. */
    @Test
    void given_suitable_and_unsuitable_sides_when_read_then_only_the_suitable_ones_are_kept() {
        String unsuitable = withoutValue(withValue(roofSide("5001"), "eignung", CLASS_6), "power");

        RoofSidesByBuilding sides =
                roofSidesServing(List.of(unsuitable, roofSide("5001"))).read();

        assertThat(sides.of("5001")).containsExactly(SOUTH_SIDE);
        assertThat(sides.anomalies()).isEmpty();
    }

    // --- fixed order ---

    /** Each side differs from the one before it in the next criterion: power, yield, direction and slope. */
    @Test
    void given_any_order_of_the_response_when_read_then_the_order_is_power_yield_direction_and_slope() {
        List<String> delivered = List.of(
                roofSide("5001", "9.0", "800.0", "40.0", "200.0"),
                roofSide("5001", "8.0", "950.0", "40.0", "200.0"),
                flatRoofSide("5001", "7.0"),
                roofSide("5001", "7.0", "950.0", "40.0", "0.0"),
                roofSide("5001", "7.0", "950.0", "30.0", "180.0"),
                roofSide("5001", "7.0", "950.0", "40.0", "180.0"),
                roofSide("5001", "7.0", "900.0", "10.0", "10.0"));
        List<RoofSide> expected = List.of(
                new RoofSide(9.0, 800.0, 40.0, Optional.of(200.0)),
                new RoofSide(8.0, 950.0, 40.0, Optional.of(200.0)),
                new RoofSide(7.0, 950.0, 2.0, Optional.empty()),
                new RoofSide(7.0, 950.0, 40.0, Optional.of(0.0)),
                new RoofSide(7.0, 950.0, 30.0, Optional.of(180.0)),
                new RoofSide(7.0, 950.0, 40.0, Optional.of(180.0)),
                new RoofSide(7.0, 900.0, 10.0, Optional.of(10.0)));
        List<String> rotated = new ArrayList<>(delivered);
        Collections.rotate(rotated, 3);

        assertThat(sidesOf5001(delivered)).containsExactlyElementsOf(expected);
        assertThat(sidesOf5001(delivered.reversed())).containsExactlyElementsOf(expected);
        assertThat(sidesOf5001(rotated)).containsExactlyElementsOf(expected);
    }

    // --- criterion 5: all sides or none ---

    @ParameterizedTest(name = "unusable side at position {0}")
    @ValueSource(ints = {0, 1, 2})
    void given_one_unusable_side_when_read_then_its_building_has_no_sides_and_the_others_keep_theirs(int position) {
        List<String> members =
                new ArrayList<>(List.of(roofSide("5001"), flatRoofSide("5001", "3.0"), roofSide("5002")));
        members.add(position, withValue(roofSide("5001"), "power", "0.0"));

        RoofSidesByBuilding sides = roofSidesServing(members).read();

        assertThat(sides.of("5001")).isEmpty();
        assertThat(sides.of("5002")).containsExactly(SOUTH_SIDE);
        assertThat(sides.anomalies()).containsExactly(new SourceAnomaly("5001", "power", "0.0"));
    }

    @Test
    void given_a_side_with_an_unknown_class_when_read_then_its_building_has_no_sides() {
        RoofSidesByBuilding sides = roofSidesServing(
                        List.of(roofSide("5001"), withValue(roofSide("5001"), "eignung", "Eignung 9 (Text)")))
                .read();

        assertThat(sides.of("5001")).isEmpty();
        assertThat(sides.anomalies()).containsExactly(new SourceAnomaly("5001", "eignung", "Eignung 9 (Text)"));
    }

    @Test
    void given_several_unusable_sides_when_read_then_every_anomaly_is_reported_in_document_order() {
        RoofSidesByBuilding sides = roofSidesServing(List.of(
                        withoutValue(roofSide("5002"), "aufstd"),
                        withValue(roofSide("5001"), "slope", "91.0"),
                        withValue(roofSide("5002"), "aspect", "400.0")))
                .read();

        assertThat(sides.of("5001")).isEmpty();
        assertThat(sides.of("5002")).isEmpty();
        assertThat(sides.anomalies())
                .containsExactly(
                        new SourceAnomaly("5002", "aufstd", SourceAnomaly.MISSING),
                        new SourceAnomaly("5001", "slope", "91.0"),
                        new SourceAnomaly("5002", "aspect", "400.0"));
    }

    // --- criterion 6: failures ---

    @ParameterizedTest(name = "{0} announced")
    @ValueSource(ints = {2, 4})
    void given_another_number_of_sides_than_announced_when_read_then_it_fails_and_names_both(int announced) {
        // The unsuitable side counts as well.
        List<String> members =
                List.of(roofSide("5001"), withValue(roofSide("5001"), "eignung", CLASS_6), roofSide("5002"));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(roofSidesAnswering(serving(members, announced))::read)
                .withMessageContaining("3")
                .withMessageContaining(String.valueOf(announced));
        assertThat(downloadDirectory).isEmptyDirectory();
    }

    @Test
    void given_unsuitable_and_unusable_sides_when_all_are_announced_then_the_count_is_right() {
        List<String> members = List.of(
                withValue(roofSide("5001"), "eignung", CLASS_6),
                withValue(roofSide("5002"), "power", "0.0"),
                roofSide("5003"));

        assertThat(roofSidesServing(members).read().of("5003")).containsExactly(SOUTH_SIDE);
    }

    @Test
    void given_an_empty_layer_when_read_then_it_fails_and_names_the_layer() {
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(roofSidesServing(List.of())::read)
                .withMessageContaining("dachseiten");
    }

    @Test
    void given_http_500_for_the_features_when_read_then_it_fails() {
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(roofSidesAnswering(servingOnlyTheHits(List.of(roofSide("5001"))))::read)
                .withMessageContaining("500");
        assertThat(downloadDirectory).isEmptyDirectory();
    }

    // --- constructor ---

    @Test
    void given_a_null_argument_when_created_then_it_fails() {
        HamburgWfsClient client = client(URI.create("http://127.0.0.1:9/wfs"));
        HamburgRoofSideMapper mapper = new HamburgRoofSideMapper();

        assertThatNullPointerException().isThrownBy(() -> new HamburgRoofSides(null, parser(), mapper));
        assertThatNullPointerException().isThrownBy(() -> new HamburgRoofSides(client, null, mapper));
        assertThatNullPointerException().isThrownBy(() -> new HamburgRoofSides(client, parser(), null));
    }

    // --- stub service ---

    private List<RoofSide> sidesOf5001(List<String> members) {
        try (WfsStubServer server = WfsStubServer.start(serving(members))) {
            return roofSides(server.baseUrl()).read().of("5001");
        }
    }

    private HamburgRoofSides roofSidesServing(List<String> members) {
        return roofSidesAnswering(serving(members));
    }

    private HamburgRoofSides roofSidesAnswering(Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        return roofSides(stub.baseUrl());
    }

    /** Wired from the constants of the classes, like the import application does. */
    private HamburgRoofSides roofSides(URI baseUrl) {
        return new HamburgRoofSides(client(baseUrl), parser(), new HamburgRoofSideMapper());
    }

    private HamburgWfsClient client(URI baseUrl) {
        return new HamburgWfsClient(
                new HamburgWfsSettings(baseUrl, Duration.ofSeconds(5), downloadDirectory),
                WfsStubServer.httpClient(),
                HamburgRoofSides.TYPE_NAME,
                HamburgRoofSides.PROPERTY_NAMES);
    }

    private static WfsFeatureParser parser() {
        return new WfsFeatureParser(
                HamburgSolarPotentialSource.SOURCE_NAMESPACE,
                HamburgSolarPotentialSource.AREA_KEY,
                HamburgSolarPotentialSource.GEOMETRY,
                HamburgSolarPotentialSource.SOURCE_SRID);
    }
}
