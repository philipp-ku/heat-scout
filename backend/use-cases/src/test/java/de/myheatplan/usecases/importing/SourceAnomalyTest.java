package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SourceAnomalyTest {

    private static final String AREA_KEY = "0100990071000000";
    private static final String FIELD = "wvg_2035";
    private static final String VALUE = "Some new category";

    @Test
    void given_area_key_field_and_value_when_created_then_all_are_kept() {
        SourceAnomaly anomaly = new SourceAnomaly(AREA_KEY, FIELD, VALUE);

        assertThat(anomaly.areaKey()).isEqualTo(AREA_KEY);
        assertThat(anomaly.field()).isEqualTo(FIELD);
        assertThat(anomaly.value()).isEqualTo(VALUE);
    }

    @Test
    void given_the_missing_marker_then_it_is_the_text_missing() {
        assertThat(SourceAnomaly.MISSING).isEqualTo("missing");
    }

    @Test
    void given_the_geometry_field_then_it_is_the_text_geometry() {
        assertThat(SourceAnomaly.GEOMETRY_FIELD).isEqualTo("geometry");
    }

    @Test
    void given_a_null_area_key_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SourceAnomaly(null, FIELD, VALUE));
    }

    @Test
    void given_a_null_field_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SourceAnomaly(AREA_KEY, null, VALUE));
    }

    @Test
    void given_a_null_value_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SourceAnomaly(AREA_KEY, FIELD, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_area_key_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SourceAnomaly(blank, FIELD, VALUE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_field_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SourceAnomaly(AREA_KEY, blank, VALUE));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_value_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SourceAnomaly(AREA_KEY, FIELD, blank));
    }
}
