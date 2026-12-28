package de.myheatplan.app.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

/**
 * Unit test of the parsing of the program argument {@code --source=<name>} before the Spring context starts
 * (#51 decision 1, #57 criterion 3): exactly one known source must be given; a missing, repeated, unknown or
 * empty argument is a usage error whose message lists the known sources.
 */
class SourceArgumentTest {

    private static final String DATASOURCE_URL = "--spring.datasource.url=jdbc:postgresql://localhost/myheatplan";
    private static final String KNOWN_SOURCES =
            "berlin, berlin-addresses, berlin-buildings, berlin-geothermal-permission,"
                    + " berlin-ground-source-yield, berlin-solar-potential,"
                    + " hamburg";

    // --- parse: exactly one known source ---

    @Test
    void given_source_hamburg_when_parsing_then_the_source_name_hamburg_is_returned() {
        assertThat(SourceArgument.parse("--source=hamburg")).isEqualTo("hamburg");
    }

    @Test
    void given_source_berlin_when_parsing_then_the_source_name_berlin_is_returned() {
        assertThat(SourceArgument.parse("--source=berlin")).isEqualTo("berlin");
    }

    @Test
    void given_source_berlin_addresses_when_parsing_then_the_source_name_berlin_addresses_is_returned() {
        assertThat(SourceArgument.parse("--source=berlin-addresses")).isEqualTo("berlin-addresses");
    }

    @Test
    void given_source_berlin_solar_potential_when_parsing_then_the_source_name_berlin_solar_potential_is_returned() {
        assertThat(SourceArgument.parse("--source=berlin-solar-potential")).isEqualTo("berlin-solar-potential");
    }

    @Test
    void given_the_source_between_other_program_arguments_when_parsing_then_the_other_arguments_are_ignored() {
        assertThat(SourceArgument.parse(DATASOURCE_URL, "--source=hamburg", "--spring.datasource.username=import"))
                .isEqualTo("hamburg");
    }

    // --- parse: usage errors (exit code 2) ---

    @Test
    void given_no_source_argument_when_parsing_then_it_fails_with_a_message_listing_the_known_sources() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SourceArgument.parse(DATASOURCE_URL))
                .withMessageContaining("--source")
                .withMessageContaining(KNOWN_SOURCES);
    }

    @Test
    void given_no_arguments_at_all_when_parsing_then_it_fails_with_a_message_listing_the_known_sources() {
        assertThatIllegalArgumentException()
                .isThrownBy(SourceArgument::parse)
                .withMessageContaining("--source")
                .withMessageContaining(KNOWN_SOURCES);
    }

    @Test
    void given_an_unknown_source_when_parsing_then_it_fails_with_a_message_naming_it_and_listing_the_known_sources() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SourceArgument.parse("--source=bremen"))
                .withMessageContaining("bremen")
                .withMessageContaining(KNOWN_SOURCES);
    }

    @Test
    void given_an_empty_source_name_when_parsing_then_it_fails_with_a_message_listing_the_known_sources() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SourceArgument.parse("--source="))
                .withMessageContaining(KNOWN_SOURCES);
    }

    @Test
    void given_two_different_sources_when_parsing_then_it_fails_with_a_message_listing_the_known_sources() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SourceArgument.parse("--source=berlin", "--source=hamburg"))
                .withMessageContaining("--source")
                .withMessageContaining(KNOWN_SOURCES);
    }

    @Test
    void given_the_same_source_twice_when_parsing_then_it_fails_as_the_argument_is_given_more_than_once() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SourceArgument.parse("--source=hamburg", "--source=hamburg"))
                .withMessageContaining("--source")
                .withMessageContaining(KNOWN_SOURCES);
    }
}
