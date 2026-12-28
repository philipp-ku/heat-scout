package de.myheatplan.adapters.importing.hamburg;

import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.TYPE_NAME;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.memberWithoutShares;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.serving;
import static de.myheatplan.adapters.importing.hamburg.HamburgHeatingMixWfsFixtures.servingWithCount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector;
import de.myheatplan.adapters.importing.wfs.BuildingCheckLayerCollector.FactReading;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.adapters.importing.wfs.WfsStubServer;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubRequest;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpType;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Function;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Reads one complete layer of a Hamburg WFS into a collector (#102, #110). The fact of the areas does not matter here;
 * the members come from the layer of the current heat supply.
 */
class HamburgLayerReaderTest {

    private static final String LAYER = "test_layer";
    private static final List<String> TWO_MEMBERS =
            List.of(memberWithoutShares("BG00002"), memberWithoutShares("BG00001"));

    private final BuildingCheckLayerCollector collector = new BuildingCheckLayerCollector(
            LAYER,
            City.HAMBURG,
            "DS-HH-01",
            HamburgHeatPumpPotentialSource.SOURCE_SRID,
            feature -> new FactReading(new HeatPumpPotential(HeatPumpType.AIR_SOURCE, OptionalInt.empty()), List.of()));

    private WfsStubServer stub;

    @TempDir
    private Path downloadDirectory;

    @AfterEach
    void stopStub() {
        if (stub != null) {
            stub.close();
        }
    }

    @Test
    void given_a_layer_with_the_announced_count_when_read_then_all_its_features_are_in_the_collector() {
        readerAnswering(serving(TWO_MEMBERS)).readInto(LAYER, collector);

        assertThat(collector.areaKeys()).containsExactly("BG00001", "BG00002");
        assertThat(stub.requests()).as("hits and GetFeature request").hasSize(2);
    }

    @ParameterizedTest(name = "{0} announced instead of 2")
    @ValueSource(strings = {"0", "1", "3"})
    void given_another_announced_count_when_read_then_it_fails_and_names_layer_and_counts(String announced) {
        HamburgLayerReader reader = readerAnswering(servingWithCount(TWO_MEMBERS, announced));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> reader.readInto(LAYER, collector))
                .withMessage("WFS returned 2 features of layer " + LAYER + " but announced " + announced
                        + " in the hits response");
    }

    @Test
    void given_an_empty_layer_that_is_announced_as_empty_when_read_then_it_fails_and_names_the_layer() {
        HamburgLayerReader reader = readerAnswering(serving(List.of()));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> reader.readInto(LAYER, collector))
                .withMessage("layer " + LAYER + " is empty");
    }

    @Test
    void given_a_failure_of_the_collector_when_read_then_it_propagates() {
        HamburgLayerReader reader =
                readerAnswering(serving(List.of(memberWithoutShares("BG00001"), memberWithoutShares("BG00001"))));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> reader.readInto(LAYER, collector))
                .withMessage("area key BG00001 occurs more than once in layer " + LAYER);
    }

    @Test
    void given_http_500_when_read_then_it_fails() {
        HamburgLayerReader reader = readerAnswering(request -> StubResponse.status(500, "Internal Server Error"));

        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> reader.readInto(LAYER, collector));
    }

    @Test
    void given_a_null_client_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HamburgLayerReader(null, parser()));
    }

    @Test
    void given_a_null_parser_when_created_then_it_fails() {
        HamburgWfsClient client = new HamburgWfsClient(HamburgWfsSettings.defaults(), WfsStubServer.httpClient());

        assertThatNullPointerException().isThrownBy(() -> new HamburgLayerReader(client, null));
    }

    private HamburgLayerReader readerAnswering(Function<StubRequest, StubResponse> responder) {
        stub = WfsStubServer.start(responder);
        HamburgWfsClient client = new HamburgWfsClient(
                new HamburgWfsSettings(stub.baseUrl(), Duration.ofSeconds(5), downloadDirectory),
                WfsStubServer.httpClient(),
                TYPE_NAME,
                List.of());
        return new HamburgLayerReader(client, parser());
    }

    private static WfsFeatureParser parser() {
        return new WfsFeatureParser(
                HamburgHeatPumpPotentialSource.SOURCE_NAMESPACE,
                "gebietseinheit",
                HamburgHeatPumpPotentialSource.GEOMETRY,
                HamburgHeatPumpPotentialSource.SOURCE_SRID);
    }
}
