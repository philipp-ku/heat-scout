package de.myheatplan.domain.search;

import static de.myheatplan.domain.search.SearchTestAreas.BERLIN_SOURCE;
import static de.myheatplan.domain.search.SearchTestAreas.area;
import static de.myheatplan.domain.search.SearchTestAreas.berlin;
import static de.myheatplan.domain.search.SearchTestAreas.hamburg;
import static de.myheatplan.domain.search.SearchTestAreas.statement;
import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Category profile of an area (#72, decision 1a): two areas have a different category if the category differs in
 * any statement with the same kind and reference year; qualifier, expected period and network kind are ignored.
 */
class CategoryProfileTest {

    private static final HeatSupplyCategory DECENTRALISED = HeatSupplyCategory.DECENTRALISED;
    private static final HeatSupplyCategory PLANNED = HeatSupplyCategory.HEAT_NETWORK_PLANNED;
    private static final HeatSupplyCategory POSSIBLE = HeatSupplyCategory.HEAT_NETWORK_POSSIBLE;

    @Test
    void given_two_areas_with_the_same_categories_in_all_years_when_comparing_profiles_then_they_are_equal() {
        HeatSupplyArea first = berlin("0011000011000001", DECENTRALISED, DECENTRALISED, PLANNED, PLANNED, PLANNED);
        HeatSupplyArea second = berlin("0011000011000002", DECENTRALISED, DECENTRALISED, PLANNED, PLANNED, PLANNED);

        CategoryProfile firstProfile = CategoryProfile.of(first);
        CategoryProfile secondProfile = CategoryProfile.of(second);

        assertThat(firstProfile).isEqualTo(secondProfile);
        assertThat(firstProfile.hashCode()).isEqualTo(secondProfile.hashCode());
    }

    @Test
    void given_two_areas_whose_category_differs_in_one_year_when_comparing_profiles_then_they_are_not_equal() {
        HeatSupplyArea first = berlin("0011000011000001", DECENTRALISED, DECENTRALISED, PLANNED, PLANNED, PLANNED);
        HeatSupplyArea second =
                berlin("0011000011000002", DECENTRALISED, DECENTRALISED, PLANNED, PLANNED, DECENTRALISED);

        assertThat(CategoryProfile.of(first)).isNotEqualTo(CategoryProfile.of(second));
    }

    @Test
    void given_two_areas_that_differ_only_in_qualifier_period_and_network_kind_when_comparing_then_they_are_equal() {
        HeatSupplyArea first = area(
                City.BERLIN,
                BERLIN_SOURCE,
                "0011000011000001",
                List.of(
                        statement(StatementKind.STATUS_QUO, 2025, DECENTRALISED),
                        detailed(2030, POSSIBLE, HeatSupplyQualifier.HIGH_SUITABILITY, null, null),
                        detailed(2035, PLANNED, null, period(2030, 2035), NetworkKind.DISTRICT_HEATING_EXTENSION),
                        detailed(2040, PLANNED, null, period(2030, 2035), NetworkKind.DISTRICT_HEATING_EXTENSION),
                        statement(StatementKind.BASE_YEAR, 2045, PLANNED)));
        HeatSupplyArea second = area(
                City.BERLIN,
                BERLIN_SOURCE,
                "0011000011000002",
                List.of(
                        statement(StatementKind.STATUS_QUO, 2025, DECENTRALISED),
                        detailed(2030, POSSIBLE, HeatSupplyQualifier.OWN_INITIATIVE_REQUIRED, null, null),
                        detailed(2035, PLANNED, null, period(2032, 2038), NetworkKind.NEW_HEAT_NETWORK),
                        detailed(2040, PLANNED, null, null, null),
                        statement(StatementKind.BASE_YEAR, 2045, PLANNED)));

        assertThat(CategoryProfile.of(first)).isEqualTo(CategoryProfile.of(second));
    }

    @Test
    void given_a_Berlin_and_a_Hamburg_area_with_the_same_category_in_2040_when_comparing_then_they_differ() {
        HeatSupplyArea berlin = berlin("0011000011000001", PLANNED);
        HeatSupplyArea hamburg = hamburg("4711", PLANNED);

        assertThat(CategoryProfile.of(berlin)).isNotEqualTo(CategoryProfile.of(hamburg));
    }

    private static SupplyStatement detailed(
            int year,
            HeatSupplyCategory category,
            HeatSupplyQualifier qualifier,
            ExpectedPeriod expectedPeriod,
            NetworkKind networkKind) {
        return new SupplyStatement(
                StatementKind.BASE_YEAR,
                Year.of(year),
                category,
                Optional.ofNullable(qualifier),
                Optional.ofNullable(expectedPeriod),
                Optional.ofNullable(networkKind));
    }

    private static ExpectedPeriod period(int from, int until) {
        return new ExpectedPeriod(Optional.of(Year.of(from)), Optional.of(Year.of(until)));
    }
}
