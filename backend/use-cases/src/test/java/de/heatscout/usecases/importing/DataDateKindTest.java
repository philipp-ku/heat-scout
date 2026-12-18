package de.heatscout.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Unit test of the kind of a data date (#52, US-105 criterion 2). */
class DataDateKindTest {

    @Test
    void given_the_data_date_kinds_then_they_are_import_date_and_revision_date_in_this_order() {
        assertThat(DataDateKind.values()).containsExactly(DataDateKind.IMPORT_DATE, DataDateKind.REVISION_DATE);
    }
}
