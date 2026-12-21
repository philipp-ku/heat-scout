package de.heatscout.app.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.junit.jupiter.api.Test;

/**
 * Unit test of the names of the known sources (#57 criterion 3, #70 criterion 4); that they match the imports wired in the
 * context is checked in {@link ImportApplicationTest}.
 */
class ImportSourceNamesTest {

    @Test
    void given_the_known_sources_then_they_are_berlin_berlin_addresses_hamburg_and_hamburg_addresses_in_this_order() {
        assertThat(ImportSourceNames.ALL).containsExactly("berlin", "berlin-addresses", "hamburg", "hamburg-addresses");
    }

    @Test
    void given_the_known_sources_then_they_are_sorted_ascending() {
        assertThat(ImportSourceNames.ALL).isSorted();
    }

    @Test
    void given_the_hamburg_address_source_then_its_name_is_hamburg_addresses() {
        assertThat(ImportSourceNames.HAMBURG_ADDRESSES).isEqualTo("hamburg-addresses");
    }

    @Test
    void given_the_known_sources_when_modifying_them_then_it_fails() {
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> ImportSourceNames.ALL.add("bremen"));
    }
}
