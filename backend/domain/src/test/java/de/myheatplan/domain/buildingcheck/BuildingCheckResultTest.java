package de.myheatplan.domain.buildingcheck;

import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.BERLIN_GEOTHERMAL_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.BERLIN_SOLAR_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.BERLIN_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.BERLIN_YIELD_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.HAMBURG_HEATING_MIX_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.HAMBURG_SOLAR_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.HAMBURG_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.age;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.airSource;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.groundSource;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.groundYield;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.heatingMix;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.permission;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.solar;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.solarWithNote;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.type;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermissionType;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYieldClass;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Result of a building check lookup (#104): at most one fact per kind, only kinds of the city. */
class BuildingCheckResultTest {

    private static final LookedUpFact GROUND_SOURCE =
            new LookedUpFact(groundSource(64), FactRelation.CONTAINS, HAMBURG_SOURCE);
    private static final LookedUpFact AIR_SOURCE =
            new LookedUpFact(airSource(81), FactRelation.NEAREST, HAMBURG_SOURCE);
    private static final LookedUpFact BUILDING_TYPE =
            new LookedUpFact(type(BuildingTypeCategory.DETACHED_HOUSE), FactRelation.CONTAINS, BERLIN_SOURCE);
    private static final LookedUpFact BUILDING_AGE =
            new LookedUpFact(age(BuildingAgeClass.SINCE_2020), FactRelation.CONTAINS, BERLIN_SOURCE);

    @Test
    void given_both_facts_of_the_city_when_created_then_each_is_found_by_its_kind() {
        BuildingCheckResult result = new BuildingCheckResult(City.HAMBURG, List.of(GROUND_SOURCE, AIR_SOURCE));

        assertThat(result.city()).isEqualTo(City.HAMBURG);
        assertThat(result.facts()).containsExactly(GROUND_SOURCE, AIR_SOURCE);
        assertThat(result.factOf(BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE)).contains(GROUND_SOURCE);
        assertThat(result.factOf(BuildingCheckKind.HEAT_PUMP_AIR_SOURCE)).contains(AIR_SOURCE);
    }

    @Test
    void given_only_one_fact_when_asking_for_the_other_kind_then_it_is_empty() {
        BuildingCheckResult result = new BuildingCheckResult(City.HAMBURG, List.of(AIR_SOURCE));

        assertThat(result.factOf(BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE)).isEmpty();
        assertThat(result.factOf(BuildingCheckKind.HEAT_PUMP_AIR_SOURCE)).contains(AIR_SOURCE);
    }

    @ParameterizedTest
    @EnumSource(BuildingCheckKind.class)
    void given_no_facts_when_asking_for_any_kind_then_it_is_empty(BuildingCheckKind kind) {
        assertThat(new BuildingCheckResult(City.BERLIN, List.of()).factOf(kind)).isEmpty();
    }

    @Test
    void given_a_fact_of_the_other_city_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new BuildingCheckResult(City.HAMBURG, List.of(GROUND_SOURCE, BUILDING_TYPE)));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new BuildingCheckResult(City.BERLIN, List.of(GROUND_SOURCE)));
    }

    @Test
    void given_two_facts_of_the_same_kind_when_created_then_it_fails() {
        LookedUpFact second = new LookedUpFact(groundSource(12), FactRelation.NEAREST, HAMBURG_SOURCE);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new BuildingCheckResult(City.HAMBURG, List.of(GROUND_SOURCE, second)));
    }

    @Test
    void given_a_mutable_list_of_facts_when_created_then_later_changes_do_not_affect_the_result() {
        List<LookedUpFact> facts = new ArrayList<>(List.of(GROUND_SOURCE));

        BuildingCheckResult result = new BuildingCheckResult(City.HAMBURG, facts);
        facts.add(AIR_SOURCE);

        assertThat(result.facts()).containsExactly(GROUND_SOURCE);
        assertThatThrownBy(() -> result.facts().add(AIR_SOURCE)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void given_a_null_city_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BuildingCheckResult(null, List.of()));
    }

    @Test
    void given_null_facts_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BuildingCheckResult(City.BERLIN, null));
    }

    // --- heat pump hint (#108) ---

    /** #108 AC1. */
    @Test
    void given_Berlin_with_type_and_age_when_asking_for_the_hint_then_it_is_the_reason_of_the_matching_rule() {
        BuildingCheckResult result = new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE, BUILDING_AGE));

        assertThat(result.heatPumpHint()).contains(HeatPumpHintReason.HOUSES_FROM_1979);
    }

    /** #108 AC2. */
    @Test
    void given_Berlin_with_only_the_type_when_asking_for_the_hint_then_the_age_is_unknown() {
        BuildingCheckResult result = new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE));

        assertThat(result.heatPumpHint()).contains(HeatPumpHintReason.BUILDING_AGE_UNKNOWN);
    }

    /** #108 AC2. */
    @Test
    void given_Berlin_with_only_the_age_when_asking_for_the_hint_then_the_type_is_unknown() {
        BuildingCheckResult result = new BuildingCheckResult(City.BERLIN, List.of(BUILDING_AGE));

        assertThat(result.heatPumpHint()).contains(HeatPumpHintReason.BUILDING_TYPE_UNKNOWN);
    }

    /** #108 AC2, decision 4: Berlin always has a hint. */
    @Test
    void given_Berlin_without_facts_when_asking_for_the_hint_then_the_type_is_unknown() {
        BuildingCheckResult result = new BuildingCheckResult(City.BERLIN, List.of());

        assertThat(result.heatPumpHint()).contains(HeatPumpHintReason.BUILDING_TYPE_UNKNOWN);
    }

    /** #108 decision 5. */
    @Test
    void given_Berlin_with_values_of_the_nearest_area_when_asking_for_the_hint_then_they_count_like_contained_ones() {
        BuildingCheckResult result = new BuildingCheckResult(
                City.BERLIN,
                List.of(
                        new LookedUpFact(
                                type(BuildingTypeCategory.APARTMENT_BUILDING), FactRelation.NEAREST, BERLIN_SOURCE),
                        new LookedUpFact(age(BuildingAgeClass.MIXED), FactRelation.NEAREST, BERLIN_SOURCE)));

        assertThat(result.heatPumpHint()).contains(HeatPumpHintReason.APARTMENTS_OLDER_OR_MIXED_AGE);
    }

    /** #108 AC6. */
    @Test
    void given_Hamburg_with_and_without_facts_when_asking_for_the_hint_then_there_is_none() {
        assertThat(new BuildingCheckResult(City.HAMBURG, List.of(GROUND_SOURCE, AIR_SOURCE)).heatPumpHint())
                .isEmpty();
        assertThat(new BuildingCheckResult(City.HAMBURG, List.of()).heatPumpHint())
                .isEmpty();
    }

    // --- geothermal permission (#114) ---

    /** #114 AC1 and AC2. */
    @ParameterizedTest
    @EnumSource(GeothermalPermissionType.class)
    void given_Berlin_with_a_geothermal_permission_when_created_then_it_is_found_by_its_kind(
            GeothermalPermissionType type) {
        LookedUpFact permission = geothermalPermission(type);

        BuildingCheckResult result =
                new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE, BUILDING_AGE, permission));

        assertThat(result.factOf(BuildingCheckKind.GEOTHERMAL_PERMISSION)).contains(permission);
        assertThat(result.factOf(BuildingCheckKind.BUILDING_TYPE)).contains(BUILDING_TYPE);
        assertThat(result.factOf(BuildingCheckKind.BUILDING_AGE)).contains(BUILDING_AGE);
    }

    /** #114 AC7. */
    @Test
    void given_Hamburg_with_a_geothermal_permission_when_created_then_it_fails() {
        LookedUpFact permission = geothermalPermission(GeothermalPermissionType.NOT_PERMITTED);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new BuildingCheckResult(City.HAMBURG, List.of(GROUND_SOURCE, permission)))
                .withMessageContaining("GEOTHERMAL_PERMISSION");
    }

    /** #114 AC5: the permission does not change the hint, whether there is a level or not. */
    @ParameterizedTest
    @EnumSource(GeothermalPermissionType.class)
    void given_any_geothermal_permission_when_asking_for_the_hint_then_it_is_the_same_as_without_it(
            GeothermalPermissionType type) {
        LookedUpFact permission = geothermalPermission(type);

        assertThat(new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE, BUILDING_AGE, permission))
                        .heatPumpHint())
                .contains(HeatPumpHintReason.HOUSES_FROM_1979);
        assertThat(new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE, permission)).heatPumpHint())
                .contains(HeatPumpHintReason.BUILDING_AGE_UNKNOWN);
        assertThat(new BuildingCheckResult(City.BERLIN, List.of(permission)).heatPumpHint())
                .contains(HeatPumpHintReason.BUILDING_TYPE_UNKNOWN);
    }

    // --- solar potential (#141) ---

    /** #141 criteria 1 and 2: 0 modules is a value, too. */
    @ParameterizedTest(name = "{0} modules")
    @ValueSource(ints = {0, 30})
    void given_Berlin_with_a_solar_potential_when_created_then_it_is_found_by_its_kind(int moduleCount) {
        LookedUpFact solarPotential = solarPotential(moduleCount);

        BuildingCheckResult result =
                new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE, BUILDING_AGE, solarPotential));

        assertThat(result.factOf(BuildingCheckKind.SOLAR_POTENTIAL)).contains(solarPotential);
        assertThat(result.factOf(BuildingCheckKind.BUILDING_TYPE)).contains(BUILDING_TYPE);
        assertThat(result.factOf(BuildingCheckKind.BUILDING_AGE)).contains(BUILDING_AGE);
    }

    /** #147 criterion 1: Hamburg has the fact, too, and still no heat pump hint. */
    @Test
    void given_Hamburg_with_a_solar_potential_when_created_then_it_is_found_by_its_kind_and_there_is_no_hint() {
        LookedUpFact solarPotential =
                new LookedUpFact(solarWithNote(12.5), FactRelation.CONTAINS, HAMBURG_SOLAR_SOURCE);

        BuildingCheckResult result =
                new BuildingCheckResult(City.HAMBURG, List.of(GROUND_SOURCE, AIR_SOURCE, solarPotential));

        assertThat(result.factOf(BuildingCheckKind.SOLAR_POTENTIAL)).contains(solarPotential);
        assertThat(result.factOf(BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE)).contains(GROUND_SOURCE);
        assertThat(result.heatPumpHint()).isEmpty();
    }

    /** #141 criterion 6: the solar potential does not change the hint, whether there is a level or not. */
    @ParameterizedTest(name = "{0} modules")
    @ValueSource(ints = {0, 30})
    void given_a_solar_potential_when_asking_for_the_hint_then_it_is_the_same_as_without_it(int moduleCount) {
        LookedUpFact solarPotential = solarPotential(moduleCount);

        assertThat(new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE, BUILDING_AGE, solarPotential))
                        .heatPumpHint())
                .contains(HeatPumpHintReason.HOUSES_FROM_1979);
        assertThat(new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE, solarPotential)).heatPumpHint())
                .contains(HeatPumpHintReason.BUILDING_AGE_UNKNOWN);
        assertThat(new BuildingCheckResult(City.BERLIN, List.of(solarPotential)).heatPumpHint())
                .contains(HeatPumpHintReason.BUILDING_TYPE_UNKNOWN);
    }

    // --- ground-source yield (#142) ---

    /** US-307 AC1. */
    @ParameterizedTest
    @EnumSource(GroundSourceYieldClass.class)
    void given_Berlin_with_a_ground_source_yield_when_created_then_it_is_found_by_its_kind(
            GroundSourceYieldClass yieldClass) {
        LookedUpFact groundSourceYield = groundSourceYield(yieldClass);

        BuildingCheckResult result =
                new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE, BUILDING_AGE, groundSourceYield));

        assertThat(result.factOf(BuildingCheckKind.GROUND_SOURCE_YIELD)).contains(groundSourceYield);
        assertThat(result.factOf(BuildingCheckKind.BUILDING_TYPE)).contains(BUILDING_TYPE);
        assertThat(result.factOf(BuildingCheckKind.BUILDING_AGE)).contains(BUILDING_AGE);
    }

    /** US-307 AC2: the domain keeps both facts side by side; the yield does not replace the permission. */
    @Test
    void given_Berlin_with_a_yield_where_geothermal_use_is_not_permitted_when_created_then_both_facts_are_found() {
        LookedUpFact permission = geothermalPermission(GeothermalPermissionType.NOT_PERMITTED);
        LookedUpFact groundSourceYield = groundSourceYield(GroundSourceYieldClass.FROM_30_TO_35);

        BuildingCheckResult result = new BuildingCheckResult(City.BERLIN, List.of(permission, groundSourceYield));

        assertThat(result.factOf(BuildingCheckKind.GEOTHERMAL_PERMISSION)).contains(permission);
        assertThat(result.factOf(BuildingCheckKind.GROUND_SOURCE_YIELD)).contains(groundSourceYield);
    }

    /** #142, decision 7: Hamburg is not part of the ticket. */
    @Test
    void given_Hamburg_with_a_ground_source_yield_when_created_then_it_fails() {
        LookedUpFact groundSourceYield = groundSourceYield(GroundSourceYieldClass.FROM_30_TO_35);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new BuildingCheckResult(City.HAMBURG, List.of(GROUND_SOURCE, groundSourceYield)))
                .withMessageContaining("GROUND_SOURCE_YIELD");
    }

    /** US-307: the yield does not change the hint, whether there is a level or not. */
    @ParameterizedTest
    @EnumSource(GroundSourceYieldClass.class)
    void given_any_ground_source_yield_when_asking_for_the_hint_then_it_is_the_same_as_without_it(
            GroundSourceYieldClass yieldClass) {
        LookedUpFact groundSourceYield = groundSourceYield(yieldClass);

        assertThat(new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE, BUILDING_AGE, groundSourceYield))
                        .heatPumpHint())
                .contains(HeatPumpHintReason.HOUSES_FROM_1979);
        assertThat(new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE, groundSourceYield)).heatPumpHint())
                .contains(HeatPumpHintReason.BUILDING_AGE_UNKNOWN);
        assertThat(new BuildingCheckResult(City.BERLIN, List.of(groundSourceYield)).heatPumpHint())
                .contains(HeatPumpHintReason.BUILDING_TYPE_UNKNOWN);
    }

    // --- heating mix (#111) ---

    /** US-304 AC1: the heating mix stands next to the heat pump potentials. */
    @Test
    void given_Hamburg_with_a_heating_mix_when_created_then_it_is_found_by_its_kind() {
        LookedUpFact heatingMix = lookedUpHeatingMix();

        BuildingCheckResult result =
                new BuildingCheckResult(City.HAMBURG, List.of(GROUND_SOURCE, AIR_SOURCE, heatingMix));

        assertThat(result.factOf(BuildingCheckKind.HEATING_MIX)).contains(heatingMix);
        assertThat(result.factOf(BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE)).contains(GROUND_SOURCE);
        assertThat(result.factOf(BuildingCheckKind.HEAT_PUMP_AIR_SOURCE)).contains(AIR_SOURCE);
    }

    /** #111 AC4. */
    @Test
    void given_Berlin_with_a_heating_mix_when_created_then_it_fails() {
        LookedUpFact heatingMix = lookedUpHeatingMix();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> new BuildingCheckResult(City.BERLIN, List.of(BUILDING_TYPE, heatingMix)))
                .withMessageContaining("HEATING_MIX");
    }

    private static LookedUpFact lookedUpHeatingMix() {
        return new LookedUpFact(heatingMix(), FactRelation.CONTAINS, HAMBURG_HEATING_MIX_SOURCE);
    }

    private static LookedUpFact groundSourceYield(GroundSourceYieldClass yieldClass) {
        return new LookedUpFact(groundYield(yieldClass), FactRelation.CONTAINS, BERLIN_YIELD_SOURCE);
    }

    private static LookedUpFact solarPotential(int moduleCount) {
        return new LookedUpFact(solar(moduleCount), FactRelation.CONTAINS, BERLIN_SOLAR_SOURCE);
    }

    private static LookedUpFact geothermalPermission(GeothermalPermissionType type) {
        return new LookedUpFact(permission(type), FactRelation.CONTAINS, BERLIN_GEOTHERMAL_SOURCE);
    }
}
