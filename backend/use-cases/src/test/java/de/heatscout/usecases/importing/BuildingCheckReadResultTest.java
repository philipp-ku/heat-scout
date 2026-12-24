package de.heatscout.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.heatscout.domain.shared.buildingcheck.BuildingCheckArea;
import de.heatscout.domain.shared.buildingcheck.HeatPumpPotential;
import de.heatscout.domain.shared.buildingcheck.HeatPumpType;
import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.domain.shared.heatsupply.SourceReference;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class BuildingCheckReadResultTest {

    private static final ImportedBuildingCheckArea AREA = area("1001");
    private static final SourceAnomaly ANOMALY = new SourceAnomaly("1001", "potenzial_luftwaermepumpen", "abc");

    @Test
    void given_areas_and_anomalies_when_created_then_both_are_kept() {
        BuildingCheckReadResult result = new BuildingCheckReadResult(List.of(AREA), List.of(ANOMALY));

        assertThat(result.areas()).containsExactly(AREA);
        assertThat(result.anomalies()).containsExactly(ANOMALY);
    }

    @Test
    void given_null_areas_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BuildingCheckReadResult(null, List.of()));
    }

    @Test
    void given_null_anomalies_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BuildingCheckReadResult(List.of(), null));
    }

    @Test
    void given_the_input_lists_are_changed_after_creation_when_reading_then_the_changes_are_not_visible() {
        List<ImportedBuildingCheckArea> areas = new ArrayList<>(List.of(AREA));
        List<SourceAnomaly> anomalies = new ArrayList<>(List.of(ANOMALY));
        BuildingCheckReadResult result = new BuildingCheckReadResult(areas, anomalies);

        areas.add(area("1002"));
        anomalies.clear();

        assertThat(result.areas()).containsExactly(AREA);
        assertThat(result.anomalies()).containsExactly(ANOMALY);
    }

    @Test
    void given_a_result_when_modifying_its_lists_then_it_fails() {
        BuildingCheckReadResult result =
                new BuildingCheckReadResult(new ArrayList<>(List.of(AREA)), new ArrayList<>(List.of(ANOMALY)));

        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> result.areas().add(AREA));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> result.anomalies().add(ANOMALY));
    }

    private static ImportedBuildingCheckArea area(String areaKey) {
        return new ImportedBuildingCheckArea(
                new BuildingCheckArea(
                        City.HAMBURG,
                        new SourceReference("DS-HH-03", areaKey),
                        new HeatPumpPotential(HeatPumpType.AIR_SOURCE, OptionalInt.empty())),
                new AreaGeometry(new byte[] {1, 2, 3}, 25832));
    }
}
