package de.myheatplan.domain.shared.heatsupply;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.time.Year;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SupplyStatementTest {

    private static final Year YEAR = Year.of(2030);
    private static final ExpectedPeriod PERIOD_2030_TO_2035 =
            new ExpectedPeriod(Optional.of(Year.of(2030)), Optional.of(Year.of(2035)));

    @Test
    void given_a_qualifier_with_category_possible_when_created_then_it_is_valid() {
        assertThatCode(() -> new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        YEAR,
                        HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                        Optional.of(HeatSupplyQualifier.HIGH_SUITABILITY),
                        Optional.empty(),
                        Optional.empty()))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(value = HeatSupplyCategory.class, mode = EnumSource.Mode.EXCLUDE, names = "HEAT_NETWORK_POSSIBLE")
    void given_a_qualifier_with_a_category_other_than_possible_when_created_then_it_fails(HeatSupplyCategory category) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        YEAR,
                        category,
                        Optional.of(HeatSupplyQualifier.SUITABILITY_GIVEN),
                        Optional.empty(),
                        Optional.empty()));
    }

    @Test
    void given_an_expected_period_with_category_planned_when_created_then_it_is_valid() {
        assertThatCode(() -> new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        YEAR,
                        HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                        Optional.empty(),
                        Optional.of(PERIOD_2030_TO_2035),
                        Optional.empty()))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(value = HeatSupplyCategory.class, mode = EnumSource.Mode.EXCLUDE, names = "HEAT_NETWORK_PLANNED")
    void given_an_expected_period_with_a_category_other_than_planned_when_created_then_it_fails(
            HeatSupplyCategory category) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        YEAR,
                        category,
                        Optional.empty(),
                        Optional.of(PERIOD_2030_TO_2035),
                        Optional.empty()));
    }

    @Test
    void given_category_planned_without_expected_period_when_created_then_it_is_valid() {
        assertThatCode(() -> new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        YEAR,
                        HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @EnumSource(NetworkKind.class)
    void given_a_network_kind_when_created_then_it_is_valid(NetworkKind networkKind) {
        assertThatCode(() -> new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        Year.of(2045),
                        HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                        Optional.empty(),
                        Optional.of(new ExpectedPeriod(Optional.of(Year.of(2040)), Optional.of(Year.of(2045)))),
                        Optional.of(networkKind)))
                .doesNotThrowAnyException();
    }

    @Test
    void given_no_network_kind_when_created_then_it_is_valid() {
        assertThatCode(() -> new SupplyStatement(
                        StatementKind.STATUS_QUO,
                        Year.of(2025),
                        HeatSupplyCategory.HEAT_NETWORK_EXISTING,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()))
                .doesNotThrowAnyException();
    }

    @Test
    void given_a_null_kind_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SupplyStatement(
                        null,
                        YEAR,
                        HeatSupplyCategory.DECENTRALISED,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()));
    }

    @Test
    void given_a_null_reference_year_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        null,
                        HeatSupplyCategory.DECENTRALISED,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()));
    }

    @Test
    void given_a_null_category_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SupplyStatement(
                        StatementKind.BASE_YEAR, YEAR, null, Optional.empty(), Optional.empty(), Optional.empty()));
    }

    @Test
    void given_a_null_qualifier_optional_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        YEAR,
                        HeatSupplyCategory.DECENTRALISED,
                        null,
                        Optional.empty(),
                        Optional.empty()));
    }

    @Test
    void given_a_null_expected_period_optional_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        YEAR,
                        HeatSupplyCategory.DECENTRALISED,
                        Optional.empty(),
                        null,
                        Optional.empty()));
    }

    @Test
    void given_a_null_network_kind_optional_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new SupplyStatement(
                        StatementKind.BASE_YEAR,
                        YEAR,
                        HeatSupplyCategory.DECENTRALISED,
                        Optional.empty(),
                        Optional.empty(),
                        null));
    }
}
