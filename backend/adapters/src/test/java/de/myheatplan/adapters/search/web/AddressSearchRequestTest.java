package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Body of the address search (#71 criterion 5, NFR-001, NFR-002): Spring logs request bodies at DEBUG through
 * {@code toString}, so it must not show the typed text.
 */
class AddressSearchRequestTest {

    @Test
    void given_a_typed_address_when_converted_to_a_string_then_the_query_is_redacted() {
        AddressSearchRequest request = new AddressSearchRequest("Quendelstieg 173k, 12355 Berlin");

        assertThat(request.toString()).doesNotContainIgnoringCase("quendel").doesNotContain("173", "12355");
    }

    @Test
    void given_a_typed_address_when_reading_the_query_then_it_is_kept() {
        assertThat(new AddressSearchRequest("Quendelstieg 173k").query()).isEqualTo("Quendelstieg 173k");
    }
}
