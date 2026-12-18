package de.heatscout.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Unit test of the data date of a data version (#52, US-105 criterion 2). */
class DataDateTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 18);

    @Test
    void given_a_date_and_a_kind_when_created_then_both_are_kept() {
        DataDate dataDate = new DataDate(DATE, DataDateKind.IMPORT_DATE);

        assertThat(dataDate.date()).isEqualTo(DATE);
        assertThat(dataDate.kind()).isEqualTo(DataDateKind.IMPORT_DATE);
    }

    @Test
    void given_a_null_date_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new DataDate(null, DataDateKind.IMPORT_DATE));
    }

    @Test
    void given_a_null_kind_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new DataDate(DATE, null));
    }
}
