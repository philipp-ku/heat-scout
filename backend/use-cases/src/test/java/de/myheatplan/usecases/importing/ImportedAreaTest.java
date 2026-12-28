package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ImportedAreaTest {

    private static final HeatSupplyArea AREA = new HeatSupplyArea(
            City.BERLIN,
            new SourceReference("DS-BER-01", "0100980021000400"),
            List.of(new SupplyStatement(
                    StatementKind.STATUS_QUO,
                    Year.of(2025),
                    HeatSupplyCategory.HEAT_NETWORK_EXISTING,
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty())));
    private static final AreaGeometry GEOMETRY = new AreaGeometry(new byte[] {1, 2, 3}, 25833);

    @Test
    void given_an_area_and_a_geometry_when_created_then_both_are_kept() {
        ImportedArea imported = new ImportedArea(AREA, GEOMETRY);

        assertThat(imported.area()).isEqualTo(AREA);
        assertThat(imported.geometry()).isEqualTo(GEOMETRY);
    }

    @Test
    void given_a_null_area_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new ImportedArea(null, GEOMETRY));
    }

    @Test
    void given_a_null_geometry_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new ImportedArea(AREA, null));
    }
}
