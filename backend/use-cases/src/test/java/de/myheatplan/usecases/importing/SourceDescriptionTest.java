package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.License;
import java.net.URI;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Unit test of the description of a data source: id, data set, license and attribution text (#52, #119, US-105). */
class SourceDescriptionTest {

    private static final String SOURCE_ID = "DS-HH-04";
    private static final DataSet DATA_SET = DataSet.HEAT_SUPPLY_AREAS;
    private static final License LICENSE = new License(
            "dl-de/by-2-0",
            "Datenlizenz Deutschland – Namensnennung – Version 2.0",
            URI.create("https://www.govdata.de/dl-de/by-2-0"));
    private static final String ATTRIBUTION =
            "Freie und Hansestadt Hamburg, Behörde für Umwelt, Klima, Energie und Agrarwirtschaft";

    @Test
    void given_source_id_license_and_attribution_text_when_created_then_all_are_kept() {
        SourceDescription description = new SourceDescription(SOURCE_ID, DATA_SET, LICENSE, Optional.of(ATTRIBUTION));

        assertThat(description.sourceId()).isEqualTo(SOURCE_ID);
        assertThat(description.license()).isEqualTo(LICENSE);
        assertThat(description.attributionText()).contains(ATTRIBUTION);
    }

    @Test
    void given_no_attribution_text_when_created_then_the_attribution_is_empty_meaning_not_required() {
        SourceDescription description = new SourceDescription(SOURCE_ID, DATA_SET, LICENSE, Optional.empty());

        assertThat(description.attributionText()).isEmpty();
    }

    @Test
    void given_a_null_source_id_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SourceDescription(null, DATA_SET, LICENSE, Optional.of(ATTRIBUTION)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_source_id_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SourceDescription(blank, DATA_SET, LICENSE, Optional.of(ATTRIBUTION)));
    }

    @Test
    void given_a_null_data_set_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SourceDescription(SOURCE_ID, null, LICENSE, Optional.of(ATTRIBUTION)));
    }

    @Test
    void given_a_source_id_and_a_data_set_when_asking_for_the_data_set_key_then_it_holds_both() {
        SourceDescription description = new SourceDescription(SOURCE_ID, DATA_SET, LICENSE, Optional.empty());

        assertThat(description.dataSetKey()).isEqualTo(new DataSetKey(SOURCE_ID, DATA_SET));
    }

    @Test
    void given_a_null_license_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SourceDescription(SOURCE_ID, DATA_SET, null, Optional.of(ATTRIBUTION)));
    }

    @Test
    void given_a_null_attribution_optional_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new SourceDescription(SOURCE_ID, DATA_SET, LICENSE, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_present_but_blank_attribution_text_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SourceDescription(SOURCE_ID, DATA_SET, LICENSE, Optional.of(blank)));
    }
}
