package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.buildingcheck.BuildingCheckArea;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpType;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class ImportedBuildingCheckAreaTest {

    private static final BuildingCheckArea AREA = new BuildingCheckArea(
            City.HAMBURG,
            new SourceReference("DS-HH-03", "1001"),
            new HeatPumpPotential(HeatPumpType.AIR_SOURCE, OptionalInt.of(57)));
    private static final AreaGeometry GEOMETRY = new AreaGeometry(new byte[] {1, 2, 3}, 25832);

    @Test
    void given_an_area_and_a_geometry_when_created_then_both_are_kept() {
        ImportedBuildingCheckArea imported = new ImportedBuildingCheckArea(AREA, GEOMETRY);

        assertThat(imported.area()).isEqualTo(AREA);
        assertThat(imported.geometry()).isEqualTo(GEOMETRY);
    }

    @Test
    void given_a_null_area_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new ImportedBuildingCheckArea(null, GEOMETRY));
    }

    @Test
    void given_a_null_geometry_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new ImportedBuildingCheckArea(AREA, null));
    }
}
