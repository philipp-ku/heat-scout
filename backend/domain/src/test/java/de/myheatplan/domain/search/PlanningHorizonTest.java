package de.myheatplan.domain.search;

import static de.myheatplan.domain.search.SearchTestAreas.BERLIN_SOURCE;
import static de.myheatplan.domain.search.SearchTestAreas.area;
import static de.myheatplan.domain.search.SearchTestAreas.berlin;
import static de.myheatplan.domain.search.SearchTestAreas.hamburg;
import static de.myheatplan.domain.search.SearchTestAreas.statement;
import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import java.time.Year;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Planning horizon 2025–2045 in steps of five years (#72 criterion 5, US-203 AC2 and AC3, decision 2): the years
 * of the horizon without any statement of an area are not covered; nothing is derived (ADR-0004).
 */
class PlanningHorizonTest {

    @Test
    void given_a_Berlin_area_with_five_statements_when_asking_for_uncovered_years_then_there_are_none() {
        HeatSupplyArea area = berlin("0011000011000001", HeatSupplyCategory.HEAT_NETWORK_PLANNED);

        assertThat(PlanningHorizon.uncoveredYears(area)).isEmpty();
    }

    @Test
    void given_a_Berlin_area_whose_statements_say_no_information_when_asking_then_no_year_is_uncovered() {
        HeatSupplyArea area = berlin("0011000011000001", HeatSupplyCategory.NO_INFORMATION);

        assertThat(PlanningHorizon.uncoveredYears(area)).isEmpty();
    }

    @Test
    void given_a_Berlin_area_without_a_statement_for_2035_when_asking_then_2035_is_uncovered() {
        HeatSupplyArea area = area(
                City.BERLIN,
                BERLIN_SOURCE,
                "0011000011000001",
                List.of(
                        statement(StatementKind.STATUS_QUO, 2025, HeatSupplyCategory.DECENTRALISED),
                        statement(StatementKind.BASE_YEAR, 2030, HeatSupplyCategory.DECENTRALISED),
                        statement(StatementKind.BASE_YEAR, 2040, HeatSupplyCategory.DECENTRALISED),
                        statement(StatementKind.BASE_YEAR, 2045, HeatSupplyCategory.DECENTRALISED)));

        assertThat(PlanningHorizon.uncoveredYears(area)).containsExactly(Year.of(2035));
    }

    @Test
    void given_a_Hamburg_area_with_its_2040_target_when_asking_then_2025_2030_2035_and_2045_are_uncovered() {
        HeatSupplyArea area = hamburg("4711", HeatSupplyCategory.HEAT_NETWORK_PLANNED);

        assertThat(PlanningHorizon.uncoveredYears(area))
                .containsExactly(Year.of(2025), Year.of(2030), Year.of(2035), Year.of(2045));
    }
}
