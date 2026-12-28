package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Unit test of the key of a data set: source id and data set, and its text form in messages (#119, ADR-0015). */
class DataSetKeyTest {

    private static final String SOURCE_ID = "DS-BER-01";

    @Test
    void given_a_source_id_and_a_data_set_when_created_then_both_are_kept() {
        DataSetKey key = new DataSetKey(SOURCE_ID, DataSet.HEAT_SUPPLY_AREAS);

        assertThat(key.sourceId()).isEqualTo(SOURCE_ID);
        assertThat(key.dataSet()).isEqualTo(DataSet.HEAT_SUPPLY_AREAS);
    }

    @Test
    void given_a_null_source_id_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new DataSetKey(null, DataSet.HEAT_SUPPLY_AREAS));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_source_id_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new DataSetKey(blank, DataSet.HEAT_SUPPLY_AREAS));
    }

    @Test
    void given_a_null_data_set_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new DataSetKey(SOURCE_ID, null));
    }

    @ParameterizedTest
    @CsvSource({"HEAT_SUPPLY_AREAS, DS-BER-01 (HEAT_SUPPLY_AREAS)", "ADDRESSES, DS-BER-01 (ADDRESSES)"})
    void given_a_key_when_converted_to_text_then_it_names_the_source_and_the_data_set(DataSet dataSet, String text) {
        assertThat(new DataSetKey(SOURCE_ID, dataSet)).hasToString(text);
    }
}
