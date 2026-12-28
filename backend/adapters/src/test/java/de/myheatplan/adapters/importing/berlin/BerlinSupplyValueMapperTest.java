package de.myheatplan.adapters.importing.berlin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class BerlinSupplyValueMapperTest {

    private static final Year YEAR_2035 = Year.of(2035);
    private static final String UNKNOWN_VALUE = "Wärmenetzgebiet - Erschließungsperspektive nach 2045";

    private final BerlinSupplyValueMapper mapper = new BerlinSupplyValueMapper();

    /** Berlin mapping table of ADR-0004: source value, category, qualifier, period from, period until. */
    static Stream<Arguments> supplyValueTable() {
        return Stream.of(
                Arguments.of("Wärmenetzgebiet - Bestand", HeatSupplyCategory.HEAT_NETWORK_EXISTING, null, null, null),
                Arguments.of(
                        "Wärmenetzgebiet - Erschließungsperspektive bis 2030",
                        HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                        null,
                        null,
                        2030),
                Arguments.of(
                        "Wärmenetzgebiet - Erschließungsperspektive zwischen 2025 und 2030",
                        HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                        null,
                        2025,
                        2030),
                Arguments.of(
                        "Wärmenetzgebiet - Erschließungsperspektive zwischen 2030 und 2035",
                        HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                        null,
                        2030,
                        2035),
                Arguments.of(
                        "Wärmenetzgebiet - Erschließungsperspektive zwischen 2035 und 2040",
                        HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                        null,
                        2035,
                        2040),
                Arguments.of(
                        "Wärmenetzgebiet - Erschließungsperspektive zwischen 2040 und 2045",
                        HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                        null,
                        2040,
                        2045),
                Arguments.of(
                        "Prüfgebiet - hohe Wärmenetzeignung",
                        HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                        HeatSupplyQualifier.HIGH_SUITABILITY,
                        null,
                        null),
                Arguments.of(
                        "Prüfgebiet - Wärmenetzeignung gegeben",
                        HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                        HeatSupplyQualifier.SUITABILITY_GIVEN,
                        null,
                        null),
                Arguments.of("Gebiet der dezentralen Versorgung", HeatSupplyCategory.DECENTRALISED, null, null, null),
                Arguments.of(
                        "Gebiet ohne berechneten Wärmebedarf",
                        HeatSupplyCategory.NO_RELEVANT_HEAT_DEMAND,
                        null,
                        null,
                        null),
                Arguments.of(
                        "Gebiet ohne relevanten Wärmeverbrauch",
                        HeatSupplyCategory.NO_RELEVANT_HEAT_DEMAND,
                        null,
                        null,
                        null));
    }

    /** All values of {@code wvg_2045_diff} found in the service on 2026-12-17 with their network kind. */
    static Stream<Arguments> diffValueTable() {
        return Stream.of(
                Arguments.of("Fernwärme-Erweiterungsgebiet bis 2030", NetworkKind.DISTRICT_HEATING_EXTENSION),
                Arguments.of(
                        "Fernwärme-Erweiterungsgebiet zwischen 2030 und 2035", NetworkKind.DISTRICT_HEATING_EXTENSION),
                Arguments.of(
                        "Fernwärme-Erweiterungsgebiet zwischen 2035 und 2040", NetworkKind.DISTRICT_HEATING_EXTENSION),
                Arguments.of(
                        "Fernwärme-Erweiterungsgebiet zwischen 2040 und 2045", NetworkKind.DISTRICT_HEATING_EXTENSION),
                Arguments.of("Gebiet mit Wärmenetzneubau bis 2030", NetworkKind.NEW_HEAT_NETWORK),
                Arguments.of("Gebiet mit Wärmenetzneubau zwischen 2030 und 2035", NetworkKind.NEW_HEAT_NETWORK),
                Arguments.of("Gebiet mit Wärmenetzneubau zwischen 2035 und 2040", NetworkKind.NEW_HEAT_NETWORK),
                Arguments.of("Gebiet mit Wärmenetzneubau zwischen 2040 und 2045", NetworkKind.NEW_HEAT_NETWORK),
                Arguments.of("Fernwärmebestandsgebiet (2025)", null),
                Arguments.of("Wärmenetzgebiet - Bestand", null),
                Arguments.of("Gebiet der dezentralen Versorgung", null),
                Arguments.of("Gebiet ohne berechneten Wärmebedarf", null),
                Arguments.of("Gebiet ohne relevanten Wärmeverbrauch", null),
                Arguments.of("Prüfgebiet - Wärmenetzeignung gegeben", null),
                Arguments.of("Prüfgebiet - hohe Wärmenetzeignung", null));
    }

    @ParameterizedTest
    @MethodSource("supplyValueTable")
    void given_a_value_of_the_adr_0004_table_when_mapped_then_category_qualifier_and_period_match_the_table(
            String sourceValue,
            HeatSupplyCategory category,
            HeatSupplyQualifier qualifier,
            Integer periodFrom,
            Integer periodUntil) {
        SupplyStatement statement = mapper.toStatement(YEAR_2035, Optional.of(sourceValue), Optional.empty());

        assertThat(statement)
                .isEqualTo(new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        YEAR_2035,
                        category,
                        Optional.ofNullable(qualifier),
                        expectedPeriod(periodFrom, periodUntil),
                        Optional.empty()));
    }

    @Test
    void given_an_absent_value_when_mapped_then_the_category_is_no_information() {
        SupplyStatement statement = mapper.toStatement(YEAR_2035, Optional.empty(), Optional.empty());

        assertThat(statement)
                .isEqualTo(new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        YEAR_2035,
                        HeatSupplyCategory.NO_INFORMATION,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                UNKNOWN_VALUE,
                "wärmenetzgebiet - bestand",
                "WÄRMENETZGEBIET - BESTAND",
                "Wärmenetzgebiet – Bestand",
                "Waermenetzgebiet - Bestand"
            })
    void given_a_value_outside_the_table_when_mapped_then_the_category_is_unknown(String sourceValue) {
        SupplyStatement statement = mapper.toStatement(YEAR_2035, Optional.of(sourceValue), Optional.empty());

        assertThat(statement)
                .isEqualTo(new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        YEAR_2035,
                        HeatSupplyCategory.UNKNOWN,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {"  Wärmenetzgebiet - Bestand", "Wärmenetzgebiet - Bestand  ", "\n Wärmenetzgebiet - Bestand\t"})
    void given_a_table_value_with_surrounding_whitespace_when_mapped_then_it_is_recognised(String sourceValue) {
        SupplyStatement statement = mapper.toStatement(YEAR_2035, Optional.of(sourceValue), Optional.empty());

        assertThat(statement.category()).isEqualTo(HeatSupplyCategory.HEAT_NETWORK_EXISTING);
    }

    @Test
    void given_reference_year_2025_when_mapped_then_the_statement_is_the_status_quo() {
        SupplyStatement statement =
                mapper.toStatement(Year.of(2025), Optional.of("Wärmenetzgebiet - Bestand"), Optional.empty());

        assertThat(statement.kind()).isEqualTo(StatementKind.STATUS_QUO);
        assertThat(statement.referenceYear()).isEqualTo(Year.of(2025));
    }

    @ParameterizedTest
    @ValueSource(ints = {2030, 2035, 2040, 2045})
    void given_a_later_base_year_when_mapped_then_the_statement_is_a_base_year_statement(int year) {
        SupplyStatement statement =
                mapper.toStatement(Year.of(year), Optional.of("Wärmenetzgebiet - Bestand"), Optional.empty());

        assertThat(statement.kind()).isEqualTo(StatementKind.BASE_YEAR);
        assertThat(statement.referenceYear()).isEqualTo(Year.of(year));
    }

    @ParameterizedTest
    @ValueSource(ints = {2020, 2024, 2026, 2031, 2050})
    void given_a_year_that_is_not_a_berlin_base_year_when_mapped_then_it_fails(int year) {
        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        mapper.toStatement(Year.of(year), Optional.of("Wärmenetzgebiet - Bestand"), Optional.empty()));
    }

    @ParameterizedTest
    @EnumSource(NetworkKind.class)
    void given_a_network_kind_when_mapped_then_it_is_set_on_the_statement(NetworkKind networkKind) {
        SupplyStatement statement = mapper.toStatement(
                Year.of(2045),
                Optional.of("Wärmenetzgebiet - Erschließungsperspektive zwischen 2030 und 2035"),
                Optional.of(networkKind));

        assertThat(statement.networkKind()).contains(networkKind);
    }

    @Test
    void given_no_network_kind_when_mapped_then_the_statement_has_none() {
        SupplyStatement statement =
                mapper.toStatement(Year.of(2045), Optional.of("Wärmenetzgebiet - Bestand"), Optional.empty());

        assertThat(statement.networkKind()).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("supplyValueTable")
    void given_a_value_of_the_adr_0004_table_when_checked_then_it_is_a_known_supply_value(String sourceValue) {
        assertThat(mapper.isKnownSupplyValue(Optional.of(sourceValue))).isTrue();
    }

    @Test
    void given_an_absent_value_when_checked_then_it_is_a_known_supply_value() {
        assertThat(mapper.isKnownSupplyValue(Optional.empty())).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {UNKNOWN_VALUE, "wärmenetzgebiet - bestand", "Fernwärmebestandsgebiet (2025)"})
    void given_a_value_outside_the_table_when_checked_then_it_is_not_a_known_supply_value(String sourceValue) {
        assertThat(mapper.isKnownSupplyValue(Optional.of(sourceValue))).isFalse();
    }

    @ParameterizedTest
    @MethodSource("diffValueTable")
    void given_a_real_diff_value_when_mapped_then_the_network_kind_matches(String diffValue, NetworkKind expected) {
        assertThat(mapper.networkKindOf(Optional.of(diffValue))).isEqualTo(Optional.ofNullable(expected));
    }

    @Test
    void given_an_absent_diff_value_when_mapped_then_there_is_no_network_kind() {
        assertThat(mapper.networkKindOf(Optional.empty())).isEmpty();
    }

    @Test
    void given_an_unknown_diff_value_when_mapped_then_there_is_no_network_kind() {
        assertThat(mapper.networkKindOf(Optional.of("Gebiet mit Wärmenetzneubau nach 2045")))
                .isEmpty();
    }

    @ParameterizedTest
    @MethodSource("diffValueTable")
    void given_a_real_diff_value_when_checked_then_it_is_a_known_diff_value(String diffValue) {
        assertThat(mapper.isKnownDiffValue(Optional.of(diffValue))).isTrue();
    }

    @Test
    void given_an_absent_diff_value_when_checked_then_it_is_a_known_diff_value() {
        assertThat(mapper.isKnownDiffValue(Optional.empty())).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Gebiet mit Wärmenetzneubau nach 2045", "fernwärmebestandsgebiet (2025)"})
    void given_an_unknown_diff_value_when_checked_then_it_is_not_a_known_diff_value(String diffValue) {
        assertThat(mapper.isKnownDiffValue(Optional.of(diffValue))).isFalse();
    }

    private static Optional<ExpectedPeriod> expectedPeriod(Integer from, Integer until) {
        if (from == null && until == null) {
            return Optional.empty();
        }
        return Optional.of(new ExpectedPeriod(
                Optional.ofNullable(from).map(Year::of),
                Optional.ofNullable(until).map(Year::of)));
    }
}
