package de.myheatplan.adapters.importing.hamburg;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class HamburgTargetScenarioMapperTest {

    private static final Year TARGET_YEAR = Year.of(2040);
    private static final String UNKNOWN_VALUE = "Wärmenetzausbau ab 2045";

    private final HamburgTargetScenarioMapper mapper = new HamburgTargetScenarioMapper();

    /** Hamburg mapping table of ADR-0004: empfehlung, category, qualifier, expected period from. */
    static Stream<Arguments> recommendationTable() {
        return Stream.of(
                Arguments.of(
                        "Vorhandenes Wärmenetz und Wärmenetzverdichtung",
                        HeatSupplyCategory.HEAT_NETWORK_EXISTING,
                        null,
                        null),
                Arguments.of("Wärmenetzausbau ab 2026", HeatSupplyCategory.HEAT_NETWORK_PLANNED, null, 2026),
                Arguments.of("Wärmenetzausbau ab 2030", HeatSupplyCategory.HEAT_NETWORK_PLANNED, null, 2030),
                Arguments.of("Wärmenetzausbau ab 2035", HeatSupplyCategory.HEAT_NETWORK_PLANNED, null, 2035),
                Arguments.of(
                        "Wärmenetzausbau, Eigeninitiative notwendig",
                        HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                        HeatSupplyQualifier.OWN_INITIATIVE_REQUIRED,
                        null),
                Arguments.of(
                        "Für dezentral und Wärmenetz gleichwertig geeignet",
                        HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                        HeatSupplyQualifier.EQUALLY_SUITED_FOR_DECENTRALISED,
                        null),
                Arguments.of("Dezentrale Wärmeversorgung", HeatSupplyCategory.DECENTRALISED, null, null));
    }

    static Stream<String> recommendations() {
        return recommendationTable().map(arguments -> (String) arguments.get()[0]);
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("recommendationTable")
    void given_a_value_of_the_mapping_table_when_mapped_then_it_is_one_target_statement_for_2040_as_in_the_table(
            String recommendation, HeatSupplyCategory category, HeatSupplyQualifier qualifier, Integer from) {
        SupplyStatement statement = mapper.toStatement(Optional.of(recommendation));

        assertThat(statement)
                .isEqualTo(new SupplyStatement(
                        StatementKind.TARGET,
                        TARGET_YEAR,
                        category,
                        Optional.ofNullable(qualifier),
                        Optional.ofNullable(from)
                                .map(year -> new ExpectedPeriod(Optional.of(Year.of(year)), Optional.empty())),
                        Optional.empty()));
    }

    @ParameterizedTest(name = "{0} is known")
    @MethodSource("recommendations")
    void given_a_value_of_the_mapping_table_when_checked_then_it_is_known(String recommendation) {
        assertThat(mapper.isKnown(Optional.of(recommendation))).isTrue();
    }

    @Test
    void given_no_empfehlung_when_mapped_then_it_is_a_target_statement_for_2040_with_no_information() {
        SupplyStatement statement = mapper.toStatement(Optional.empty());

        assertThat(statement)
                .isEqualTo(new SupplyStatement(
                        StatementKind.TARGET,
                        TARGET_YEAR,
                        HeatSupplyCategory.NO_INFORMATION,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()));
    }

    @Test
    void given_no_empfehlung_when_checked_then_it_counts_as_known() {
        assertThat(mapper.isKnown(Optional.empty())).isTrue();
    }

    @Test
    void given_a_value_outside_the_mapping_table_when_mapped_then_it_is_a_target_statement_for_2040_with_unknown() {
        SupplyStatement statement = mapper.toStatement(Optional.of(UNKNOWN_VALUE));

        assertThat(statement)
                .isEqualTo(new SupplyStatement(
                        StatementKind.TARGET,
                        TARGET_YEAR,
                        HeatSupplyCategory.UNKNOWN,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()));
    }

    @Test
    void given_a_value_outside_the_mapping_table_when_checked_then_it_is_not_known() {
        assertThat(mapper.isKnown(Optional.of(UNKNOWN_VALUE))).isFalse();
    }

    @Test
    void given_a_berlin_value_when_mapped_then_it_is_unknown_and_not_known() {
        Optional<String> berlinValue = Optional.of("Wärmenetzgebiet - Bestand");

        assertThat(mapper.toStatement(berlinValue).category()).isEqualTo(HeatSupplyCategory.UNKNOWN);
        assertThat(mapper.isKnown(berlinValue)).isFalse();
    }
}
