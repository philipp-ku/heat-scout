package de.myheatplan.domain.shared.heatsupply;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SourceReferenceTest {

    private static final String SOURCE_ID = "DS-BER-01";
    private static final String AREA_KEY = "0011000011000001";

    @Test
    void given_a_source_id_and_an_area_key_when_created_then_it_is_valid() {
        assertThatCode(() -> new SourceReference(SOURCE_ID, AREA_KEY)).doesNotThrowAnyException();
    }

    @Test
    void given_a_null_source_id_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SourceReference(null, AREA_KEY));
    }

    @Test
    void given_a_null_area_key_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SourceReference(SOURCE_ID, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_source_id_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SourceReference(blank, AREA_KEY));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_area_key_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new SourceReference(SOURCE_ID, blank));
    }
}
