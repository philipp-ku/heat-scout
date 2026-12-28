package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import de.myheatplan.domain.search.AreaLookupResult;
import de.myheatplan.domain.search.AreaRelation;
import de.myheatplan.domain.search.LookedUpArea;
import de.myheatplan.domain.search.LookupResultKind;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.ExpectedPeriod;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Maps the domain result of a lookup to the response DTOs (#72 criteria 1–5, decision 3): result kind, boundary
 * flag, relation per area, the full outlook with optional values as {@code null} and the uncovered years.
 */
class LookupResponseMapperTest {

    private static final String BERLIN = "DS-BER-01";
    private static final String HAMBURG = "DS-HH-04";

    private final LookupResponseMapper mapper = new LookupResponseMapper();

    @Test
    void given_an_inside_result_when_mapping_then_kind_relation_and_area_identity_are_kept() {
        AreaLookupResult result = new AreaLookupResult(
                LookupResultKind.INSIDE,
                false,
                List.of(new LookedUpArea(berlin("0011000011000001"), AreaRelation.CONTAINS, List.of())));

        HeatSupplyAreaLookupResponse response = mapper.toResponse(result);

        assertThat(response.result()).isEqualTo(LookupResultKind.INSIDE);
        assertThat(response.boundary()).isFalse();
        assertThat(response.areas())
                .extracting(
                        LookedUpAreaResponse::relation,
                        LookedUpAreaResponse::city,
                        LookedUpAreaResponse::sourceId,
                        LookedUpAreaResponse::areaKey)
                .containsExactly(tuple(AreaRelation.CONTAINS, City.BERLIN, BERLIN, "0011000011000001"));
        assertThat(response.areas().getFirst().uncoveredYears()).isEmpty();
    }

    @Test
    void given_a_nearest_result_with_a_nearby_area_when_mapping_then_both_relations_and_the_boundary_are_kept() {
        AreaLookupResult result = new AreaLookupResult(
                LookupResultKind.NEAREST,
                true,
                List.of(
                        new LookedUpArea(berlin("0011000011000001"), AreaRelation.NEAREST, List.of()),
                        new LookedUpArea(berlin("0011000011000002"), AreaRelation.NEARBY, List.of())));

        HeatSupplyAreaLookupResponse response = mapper.toResponse(result);

        assertThat(response.result()).isEqualTo(LookupResultKind.NEAREST);
        assertThat(response.boundary()).isTrue();
        assertThat(response.areas())
                .extracting(LookedUpAreaResponse::relation, LookedUpAreaResponse::areaKey)
                .containsExactly(
                        tuple(AreaRelation.NEAREST, "0011000011000001"),
                        tuple(AreaRelation.NEARBY, "0011000011000002"));
    }

    @Test
    void given_no_information_when_mapping_then_the_response_has_no_areas_and_no_boundary() {
        HeatSupplyAreaLookupResponse response = mapper.toResponse(AreaLookupResult.noInformation());

        assertThat(response.result()).isEqualTo(LookupResultKind.NO_INFORMATION);
        assertThat(response.boundary()).isFalse();
        assertThat(response.areas()).isEmpty();
    }

    @Test
    void given_statements_with_and_without_optional_values_when_mapping_then_each_value_is_mapped_or_null() {
        AreaLookupResult result = new AreaLookupResult(
                LookupResultKind.INSIDE,
                false,
                List.of(new LookedUpArea(berlin("0011000011000001"), AreaRelation.CONTAINS, List.of())));

        List<SupplyStatementResponse> statements =
                mapper.toResponse(result).areas().getFirst().statements();

        assertThat(statements)
                .extracting(
                        SupplyStatementResponse::kind,
                        SupplyStatementResponse::referenceYear,
                        SupplyStatementResponse::category,
                        SupplyStatementResponse::qualifier,
                        SupplyStatementResponse::networkKind)
                .containsExactly(
                        tuple(
                                StatementKind.STATUS_QUO,
                                2025,
                                HeatSupplyCategory.HEAT_NETWORK_EXISTING,
                                null,
                                NetworkKind.DISTRICT_HEATING_EXTENSION),
                        tuple(
                                StatementKind.BASE_YEAR,
                                2030,
                                HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                                HeatSupplyQualifier.SUITABILITY_GIVEN,
                                null),
                        tuple(StatementKind.BASE_YEAR, 2035, HeatSupplyCategory.HEAT_NETWORK_PLANNED, null, null),
                        tuple(
                                StatementKind.BASE_YEAR,
                                2040,
                                HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                                null,
                                NetworkKind.NEW_HEAT_NETWORK),
                        tuple(StatementKind.BASE_YEAR, 2045, HeatSupplyCategory.HEAT_NETWORK_PLANNED, null, null));
        assertThat(statements)
                .extracting(SupplyStatementResponse::expectedPeriod)
                .containsExactly(
                        null,
                        null,
                        new ExpectedPeriodResponse(2030, null),
                        new ExpectedPeriodResponse(null, 2040),
                        new ExpectedPeriodResponse(2031, 2039));
    }

    @Test
    void given_a_Hamburg_area_when_mapping_then_its_uncovered_years_are_listed() {
        HeatSupplyArea hamburg = new HeatSupplyArea(
                City.HAMBURG,
                new SourceReference(HAMBURG, "4711"),
                List.of(new SupplyStatement(
                        StatementKind.TARGET,
                        Year.of(2040),
                        HeatSupplyCategory.DECENTRALISED,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty())));
        AreaLookupResult result = new AreaLookupResult(
                LookupResultKind.INSIDE,
                false,
                List.of(new LookedUpArea(
                        hamburg,
                        AreaRelation.CONTAINS,
                        List.of(Year.of(2025), Year.of(2030), Year.of(2035), Year.of(2045)))));

        LookedUpAreaResponse area = mapper.toResponse(result).areas().getFirst();

        assertThat(area.city()).isEqualTo(City.HAMBURG);
        assertThat(area.sourceId()).isEqualTo(HAMBURG);
        assertThat(area.statements())
                .extracting(SupplyStatementResponse::kind, SupplyStatementResponse::referenceYear)
                .containsExactly(tuple(StatementKind.TARGET, 2040));
        assertThat(area.uncoveredYears()).containsExactly(2025, 2030, 2035, 2045);
    }

    /**
     * A Berlin area with a network kind in 2025, a qualifier in 2030 and an expected period with only a start
     * (2035), only an end (2040) and both bounds (2045).
     */
    private static HeatSupplyArea berlin(String areaKey) {
        return new HeatSupplyArea(
                City.BERLIN,
                new SourceReference(BERLIN, areaKey),
                List.of(
                        new SupplyStatement(
                                StatementKind.STATUS_QUO,
                                Year.of(2025),
                                HeatSupplyCategory.HEAT_NETWORK_EXISTING,
                                Optional.empty(),
                                Optional.empty(),
                                Optional.of(NetworkKind.DISTRICT_HEATING_EXTENSION)),
                        new SupplyStatement(
                                StatementKind.BASE_YEAR,
                                Year.of(2030),
                                HeatSupplyCategory.HEAT_NETWORK_POSSIBLE,
                                Optional.of(HeatSupplyQualifier.SUITABILITY_GIVEN),
                                Optional.empty(),
                                Optional.empty()),
                        planned(2035, Optional.of(Year.of(2030)), Optional.empty(), Optional.empty()),
                        planned(
                                2040,
                                Optional.empty(),
                                Optional.of(Year.of(2040)),
                                Optional.of(NetworkKind.NEW_HEAT_NETWORK)),
                        planned(2045, Optional.of(Year.of(2031)), Optional.of(Year.of(2039)), Optional.empty())));
    }

    private static SupplyStatement planned(
            int year, Optional<Year> from, Optional<Year> until, Optional<NetworkKind> networkKind) {
        return new SupplyStatement(
                StatementKind.BASE_YEAR,
                Year.of(year),
                HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                Optional.empty(),
                Optional.of(new ExpectedPeriod(from, until)),
                networkKind);
    }
}
