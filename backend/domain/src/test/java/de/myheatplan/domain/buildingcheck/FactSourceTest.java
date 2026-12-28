package de.myheatplan.domain.buildingcheck;

import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.DATA_DATE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.LICENSE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Source of a building check fact with license, attribution and data date (#104, US-301 AC2, NFR-011). */
class FactSourceTest {

    private static final String SOURCE_ID = "DS-HH-03";
    private static final Optional<String> ATTRIBUTION = Optional.of("Freie und Hansestadt Hamburg");

    @Test
    void given_a_source_with_attribution_when_created_then_all_values_are_kept() {
        FactSource source = new FactSource(SOURCE_ID, LICENSE, ATTRIBUTION, DATA_DATE);

        assertThat(source.sourceId()).isEqualTo(SOURCE_ID);
        assertThat(source.license()).isEqualTo(LICENSE);
        assertThat(source.attributionText()).isEqualTo(ATTRIBUTION);
        assertThat(source.dataDate()).isEqualTo(DATA_DATE);
    }

    @Test
    void given_a_source_without_attribution_when_created_then_it_is_valid() {
        FactSource source = new FactSource("DS-BER-01", LICENSE, Optional.empty(), DATA_DATE);

        assertThat(source.attributionText()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_source_id_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new FactSource(blank, LICENSE, ATTRIBUTION, DATA_DATE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_attribution_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new FactSource(SOURCE_ID, LICENSE, Optional.of(blank), DATA_DATE));
    }

    @Test
    void given_a_null_source_id_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new FactSource(null, LICENSE, ATTRIBUTION, DATA_DATE));
    }

    @Test
    void given_a_null_license_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new FactSource(SOURCE_ID, null, ATTRIBUTION, DATA_DATE));
    }

    @Test
    void given_a_null_attribution_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new FactSource(SOURCE_ID, LICENSE, null, DATA_DATE));
    }

    @Test
    void given_a_null_data_date_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new FactSource(SOURCE_ID, LICENSE, ATTRIBUTION, null));
    }
}
