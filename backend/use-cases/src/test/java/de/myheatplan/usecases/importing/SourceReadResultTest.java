package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SourceReadResultTest {

    private static final ImportedArea AREA = new ImportedArea(
            new HeatSupplyArea(
                    City.BERLIN,
                    new SourceReference("DS-BER-01", "0100980021000400"),
                    List.of(new SupplyStatement(
                            StatementKind.STATUS_QUO,
                            Year.of(2025),
                            HeatSupplyCategory.HEAT_NETWORK_EXISTING,
                            Optional.empty(),
                            Optional.empty(),
                            Optional.empty()))),
            new AreaGeometry(new byte[] {1, 2, 3}, 25833));
    private static final SourceAnomaly ANOMALY =
            new SourceAnomaly("0100990071000000", "aa_waermeversorgungsgeb_2045", "missing");

    @Test
    void given_areas_and_anomalies_when_created_then_both_are_kept() {
        SourceReadResult result = new SourceReadResult(List.of(AREA), List.of(ANOMALY));

        assertThat(result.areas()).containsExactly(AREA);
        assertThat(result.anomalies()).containsExactly(ANOMALY);
    }

    @Test
    void given_empty_lists_when_created_then_the_result_is_empty() {
        SourceReadResult result = new SourceReadResult(List.of(), List.of());

        assertThat(result.areas()).isEmpty();
        assertThat(result.anomalies()).isEmpty();
    }

    @Test
    void given_null_areas_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SourceReadResult(null, List.of()));
    }

    @Test
    void given_null_anomalies_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SourceReadResult(List.of(), null));
    }

    @Test
    void given_a_null_area_element_when_created_then_it_fails() {
        List<ImportedArea> areas = Arrays.asList(AREA, null);

        assertThatNullPointerException().isThrownBy(() -> new SourceReadResult(areas, List.of()));
    }

    @Test
    void given_a_null_anomaly_element_when_created_then_it_fails() {
        List<SourceAnomaly> anomalies = Arrays.asList(ANOMALY, null);

        assertThatNullPointerException().isThrownBy(() -> new SourceReadResult(List.of(), anomalies));
    }

    @Test
    void given_the_input_lists_are_changed_after_creation_when_reading_then_the_changes_are_not_visible() {
        List<ImportedArea> areas = new ArrayList<>(List.of(AREA));
        List<SourceAnomaly> anomalies = new ArrayList<>(List.of(ANOMALY));
        SourceReadResult result = new SourceReadResult(areas, anomalies);

        areas.clear();
        anomalies.clear();

        assertThat(result.areas()).containsExactly(AREA);
        assertThat(result.anomalies()).containsExactly(ANOMALY);
    }

    @Test
    void given_a_result_when_modifying_its_lists_then_it_fails() {
        SourceReadResult result = new SourceReadResult(new ArrayList<>(List.of(AREA)), new ArrayList<>());

        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> result.areas().add(AREA));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> result.anomalies().add(ANOMALY));
    }
}
