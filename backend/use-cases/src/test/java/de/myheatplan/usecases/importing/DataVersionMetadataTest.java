package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import java.net.URI;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Unit test of the metadata stored with every data version (#52, US-105 criterion 1). */
class DataVersionMetadataTest {

    private static final SourceDescription SOURCE = new SourceDescription(
            "DS-BER-01",
            DataSet.HEAT_SUPPLY_AREAS,
            new License(
                    "dl-de/zero-2-0",
                    "Datenlizenz Deutschland – Zero – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/zero-2-0")),
            Optional.empty());
    private static final DataDate DATA_DATE = new DataDate(LocalDate.of(2026, 12, 18), DataDateKind.IMPORT_DATE);

    @Test
    void given_a_source_description_and_a_data_date_when_created_then_both_are_kept() {
        DataVersionMetadata metadata = new DataVersionMetadata(SOURCE, DATA_DATE);

        assertThat(metadata.source()).isEqualTo(SOURCE);
        assertThat(metadata.dataDate()).isEqualTo(DATA_DATE);
    }

    @Test
    void given_a_null_source_description_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new DataVersionMetadata(null, DATA_DATE));
    }

    @Test
    void given_a_null_data_date_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new DataVersionMetadata(SOURCE, null));
    }
}
