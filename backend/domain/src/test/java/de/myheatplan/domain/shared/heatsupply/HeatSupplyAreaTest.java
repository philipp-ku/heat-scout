package de.myheatplan.domain.shared.heatsupply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class HeatSupplyAreaTest {

    private static final SourceReference BERLIN_REF = new SourceReference("DS-BER-01", "0011000011000001");
    private static final SourceReference HAMBURG_REF = new SourceReference("DS-HH-04", "4711");

    @Test
    void given_a_Berlin_area_when_built_from_the_five_base_years_then_it_holds_one_statement_per_base_year() {
        List<SupplyStatement> fiveBaseYears = List.of(
                statement(StatementKind.STATUS_QUO, 2025),
                statement(StatementKind.BASE_YEAR, 2030),
                statement(StatementKind.BASE_YEAR, 2035),
                statement(StatementKind.BASE_YEAR, 2040),
                statement(StatementKind.BASE_YEAR, 2045));

        HeatSupplyArea area = new HeatSupplyArea(City.BERLIN, BERLIN_REF, fiveBaseYears);

        assertThat(area.outlook())
                .extracting(SupplyStatement::kind, SupplyStatement::referenceYear)
                .containsExactly(
                        tuple(StatementKind.STATUS_QUO, Year.of(2025)),
                        tuple(StatementKind.BASE_YEAR, Year.of(2030)),
                        tuple(StatementKind.BASE_YEAR, Year.of(2035)),
                        tuple(StatementKind.BASE_YEAR, Year.of(2040)),
                        tuple(StatementKind.BASE_YEAR, Year.of(2045)));
    }

    @Test
    void given_a_Hamburg_area_with_one_target_statement_when_created_then_it_is_valid() {
        SupplyStatement target = new SupplyStatement(
                StatementKind.TARGET,
                Year.of(2040),
                HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                Optional.empty(),
                Optional.of(new ExpectedPeriod(Optional.of(Year.of(2030)), Optional.empty())),
                Optional.empty());

        HeatSupplyArea area = new HeatSupplyArea(City.HAMBURG, HAMBURG_REF, List.of(target));

        assertThat(area.outlook()).containsExactly(target);
    }

    @Test
    void given_an_unsorted_outlook_when_created_then_statements_are_sorted_by_reference_year() {
        List<SupplyStatement> unsorted = List.of(
                statement(StatementKind.BASE_YEAR, 2040),
                statement(StatementKind.STATUS_QUO, 2025),
                statement(StatementKind.BASE_YEAR, 2045),
                statement(StatementKind.BASE_YEAR, 2030),
                statement(StatementKind.BASE_YEAR, 2035));

        HeatSupplyArea area = new HeatSupplyArea(City.BERLIN, BERLIN_REF, unsorted);

        assertThat(area.outlook())
                .extracting(SupplyStatement::referenceYear)
                .containsExactly(Year.of(2025), Year.of(2030), Year.of(2035), Year.of(2040), Year.of(2045));
    }

    @Test
    void given_an_empty_outlook_when_created_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new HeatSupplyArea(City.BERLIN, BERLIN_REF, List.of()));
    }

    @Test
    void given_two_statements_with_the_same_kind_and_reference_year_when_created_then_it_fails() {
        List<SupplyStatement> duplicate =
                List.of(statement(StatementKind.BASE_YEAR, 2030), statement(StatementKind.BASE_YEAR, 2030));

        assertThatIllegalArgumentException().isThrownBy(() -> new HeatSupplyArea(City.BERLIN, BERLIN_REF, duplicate));
    }

    @Test
    void given_two_status_quo_statements_when_created_then_it_fails() {
        List<SupplyStatement> twoStatusQuo =
                List.of(statement(StatementKind.STATUS_QUO, 2025), statement(StatementKind.STATUS_QUO, 2026));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HeatSupplyArea(City.BERLIN, BERLIN_REF, twoStatusQuo));
    }

    @Test
    void given_a_null_city_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(
                        () -> new HeatSupplyArea(null, BERLIN_REF, List.of(statement(StatementKind.STATUS_QUO, 2025))));
    }

    @Test
    void given_a_null_source_reference_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() ->
                        new HeatSupplyArea(City.BERLIN, null, List.of(statement(StatementKind.STATUS_QUO, 2025))));
    }

    @Test
    void given_a_null_outlook_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HeatSupplyArea(City.BERLIN, BERLIN_REF, null));
    }

    @Test
    void given_an_outlook_containing_null_when_created_then_it_fails_with_a_clear_message() {
        List<SupplyStatement> withNull = new ArrayList<>();
        withNull.add(statement(StatementKind.STATUS_QUO, 2025));
        withNull.add(null);

        assertThatNullPointerException()
                .isThrownBy(() -> new HeatSupplyArea(City.BERLIN, BERLIN_REF, withNull))
                .withMessageContaining("outlook")
                .withMessageContaining("null");
    }

    @Test
    void given_the_input_list_is_mutated_after_creation_then_the_outlook_is_unchanged() {
        List<SupplyStatement> input = new ArrayList<>(List.of(statement(StatementKind.STATUS_QUO, 2025)));
        HeatSupplyArea area = new HeatSupplyArea(City.BERLIN, BERLIN_REF, input);

        input.add(statement(StatementKind.BASE_YEAR, 2030));

        assertThat(area.outlook()).extracting(SupplyStatement::referenceYear).containsExactly(Year.of(2025));
    }

    @Test
    void given_an_area_when_its_outlook_is_modified_then_it_fails() {
        HeatSupplyArea area = new HeatSupplyArea(
                City.BERLIN, BERLIN_REF, new ArrayList<>(List.of(statement(StatementKind.STATUS_QUO, 2025))));

        assertThatThrownBy(() -> area.outlook().add(statement(StatementKind.BASE_YEAR, 2030)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void given_two_areas_with_equal_values_then_they_are_equal() {
        HeatSupplyArea first =
                new HeatSupplyArea(City.BERLIN, BERLIN_REF, List.of(statement(StatementKind.STATUS_QUO, 2025)));
        HeatSupplyArea second = new HeatSupplyArea(
                City.BERLIN,
                new SourceReference("DS-BER-01", "0011000011000001"),
                List.of(statement(StatementKind.STATUS_QUO, 2025)));

        assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
    }

    private static SupplyStatement statement(StatementKind kind, int referenceYear) {
        return new SupplyStatement(
                kind,
                Year.of(referenceYear),
                HeatSupplyCategory.DECENTRALISED,
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }
}
