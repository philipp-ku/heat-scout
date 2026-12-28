package de.myheatplan.adapters.importing.berlin;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.shared.buildingcheck.GeothermalPermissionType;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Maps the German values of the Berlin geothermal permission layer (#113 AC3 and AC6, US-305, R-011). */
class BerlinGeothermalPermissionValueMapperTest {

    private final BerlinGeothermalPermissionValueMapper mapper = new BerlinGeothermalPermissionValueMapper();

    /** All values of {@code typ} found in the service on 2026-12-25. */
    static Stream<Arguments> valueTable() {
        return Stream.of(
                Arguments.of("kein weiteres Handlungserfordernis", GeothermalPermissionType.NO_FURTHER_MEASURES),
                Arguments.of(
                        "geologische Begleitung mindestens der ersten Bohrung des Vorhabens erforderlich",
                        GeothermalPermissionType.FIRST_BOREHOLE_SUPERVISED),
                Arguments.of(
                        "geologische Begleitung sowie automatisierte Überwachung und Dokumentation der Abdichtung"
                                + " aller Bohrungen erforderlich",
                        GeothermalPermissionType.ALL_BOREHOLES_SUPERVISED_AND_MONITORED),
                Arguments.of(
                        "Erdwärmenutzung nicht zulässig (Wasserschutzgebiete)", GeothermalPermissionType.NOT_PERMITTED),
                Arguments.of("Gewässer", GeothermalPermissionType.WATER));
    }

    @ParameterizedTest(name = "{0} is {1}")
    @MethodSource("valueTable")
    void given_a_documented_value_when_mapped_then_it_is_its_own_permission_type(
            String sourceValue, GeothermalPermissionType expected) {
        assertThat(mapper.toPermissionType(sourceValue)).contains(expected);
    }

    @Test
    void given_the_documented_values_then_every_permission_type_has_exactly_one_source_value() {
        assertThat(valueTable().map(row -> row.get()[1]))
                .containsExactlyInAnyOrder((Object[]) GeothermalPermissionType.values());
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(
            strings = {
                "Erdwärmenutzung nicht zulässig",
                "Erdwärmenutzung zulässig",
                "erdwärmenutzung nicht zulässig (wasserschutzgebiete)",
                "Erdwaermenutzung nicht zulaessig (Wasserschutzgebiete)",
                "geologische Begleitung",
                "geologische Begleitung mindestens der ersten Bohrung",
                "geologische Begleitung sowie automatisierte Überwachung und Dokumentation der Abdichtung aller"
                        + " Bohrungen",
                "Kein weiteres Handlungserfordernis",
                "kein weiteres Handlungserfordernis.",
                " kein weiteres Handlungserfordernis",
                "gewässer",
                "GEWÄSSER",
                "Gewässer ",
                "WATER",
                "unbekannt",
                ""
            })
    void given_a_shortened_text_another_case_or_an_unlisted_text_when_mapped_then_there_is_no_permission_type(
            String sourceValue) {
        assertThat(mapper.toPermissionType(sourceValue)).isEmpty();
    }
}
