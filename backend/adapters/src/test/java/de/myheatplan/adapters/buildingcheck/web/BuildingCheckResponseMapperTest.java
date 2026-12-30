package de.myheatplan.adapters.buildingcheck.web;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.buildingcheck.BuildingCheckResult;
import de.myheatplan.domain.buildingcheck.CompassDirection;
import de.myheatplan.domain.buildingcheck.FactRelation;
import de.myheatplan.domain.buildingcheck.FactSource;
import de.myheatplan.domain.buildingcheck.HeatPumpHintLevel;
import de.myheatplan.domain.buildingcheck.HeatPumpHintReason;
import de.myheatplan.domain.buildingcheck.LookedUpFact;
import de.myheatplan.domain.buildingcheck.RoofRating;
import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermission;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermissionType;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYield;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYieldClass;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpType;
import de.myheatplan.domain.shared.buildingcheck.HeatingMix;
import de.myheatplan.domain.shared.buildingcheck.HeatingShares;
import de.myheatplan.domain.shared.buildingcheck.RoofSide;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarNote;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.domain.shared.heatsupply.City;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Maps the domain result of a building check lookup to the response DTOs (#104 decisions 1, 2, 3, 7 and 8): one named
 * field per fact, facts of the other city absent, {@code NO_INFORMATION} with nothing but the status.
 */
class BuildingCheckResponseMapperTest {

    private static final FactSource HAMBURG_SOURCE = new FactSource(
            "DS-HH-03",
            new License(
                    "dl-de/by-2-0",
                    "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/by-2-0")),
            Optional.of("Freie und Hansestadt Hamburg"),
            new DataDate(LocalDate.of(2026, 12, 24), DataDateKind.IMPORT_DATE));
    private static final FactSource BERLIN_SOURCE = new FactSource(
            "DS-BER-01",
            new License(
                    "dl-de/zero-2-0",
                    "Datenlizenz Deutschland – Zero – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/zero-2-0")),
            Optional.empty(),
            new DataDate(LocalDate.of(2026, 7, 31), DataDateKind.REVISION_DATE));
    private static final FactSource BERLIN_GEOTHERMAL_SOURCE = new FactSource(
            "DS-BER-03",
            BERLIN_SOURCE.license(),
            Optional.of("Geoportal Berlin"),
            new DataDate(LocalDate.of(2026, 12, 25), DataDateKind.IMPORT_DATE));
    private static final FactSourceResponse HAMBURG_SOURCE_RESPONSE = new FactSourceResponse(
            "DS-HH-03",
            "Freie und Hansestadt Hamburg",
            "Datenlizenz Deutschland – Namensnennung – Version 2.0",
            "https://www.govdata.de/dl-de/by-2-0",
            LocalDate.of(2026, 12, 24),
            DataDateKind.IMPORT_DATE);
    private static final FactSourceResponse BERLIN_SOURCE_RESPONSE = new FactSourceResponse(
            "DS-BER-01",
            null,
            "Datenlizenz Deutschland – Zero – Version 2.0",
            "https://www.govdata.de/dl-de/zero-2-0",
            LocalDate.of(2026, 7, 31),
            DataDateKind.REVISION_DATE);
    private static final FactSourceResponse BERLIN_GEOTHERMAL_SOURCE_RESPONSE = new FactSourceResponse(
            "DS-BER-03",
            "Geoportal Berlin",
            "Datenlizenz Deutschland – Zero – Version 2.0",
            "https://www.govdata.de/dl-de/zero-2-0",
            LocalDate.of(2026, 12, 25),
            DataDateKind.IMPORT_DATE);
    private static final URI CALCULATOR_URL = URI.create("https://solarrechner.berlin.de/solarrechner?g=52.5,%2013.6");
    private static final FactSource BERLIN_SOLAR_SOURCE = new FactSource(
            "DS-BER-04",
            BERLIN_SOURCE.license(),
            Optional.of("Geoportal Berlin / Solarpotenzial - Solarrechner (Umweltatlas)"),
            new DataDate(LocalDate.of(2026, 12, 25), DataDateKind.IMPORT_DATE));
    private static final FactSourceResponse BERLIN_SOLAR_SOURCE_RESPONSE = new FactSourceResponse(
            "DS-BER-04",
            "Geoportal Berlin / Solarpotenzial - Solarrechner (Umweltatlas)",
            "Datenlizenz Deutschland – Zero – Version 2.0",
            "https://www.govdata.de/dl-de/zero-2-0",
            LocalDate.of(2026, 12, 25),
            DataDateKind.IMPORT_DATE);
    private static final URI HAMBURG_CALCULATOR_URL =
            URI.create("https://hamburg.o.geoplex.de/solar/app?building=5001");
    private static final FactSource HAMBURG_SOLAR_SOURCE = new FactSource(
            "DS-HH-06",
            HAMBURG_SOURCE.license(),
            Optional.of("Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)"),
            new DataDate(LocalDate.of(2026, 12, 26), DataDateKind.IMPORT_DATE));
    private static final FactSourceResponse HAMBURG_SOLAR_SOURCE_RESPONSE = new FactSourceResponse(
            "DS-HH-06",
            "Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung (LGV)",
            "Datenlizenz Deutschland – Namensnennung – Version 2.0",
            "https://www.govdata.de/dl-de/by-2-0",
            LocalDate.of(2026, 12, 26),
            DataDateKind.IMPORT_DATE);
    private static final SolarPotentialResponse NO_SOLAR_POTENTIAL =
            new SolarPotentialResponse(FactStatus.NO_INFORMATION, null, null, null, null, null, null, null, null, null);
    private static final GeothermalPermissionResponse NO_PERMISSION =
            new GeothermalPermissionResponse(FactStatus.NO_INFORMATION, null, null, null);
    private static final FactSource BERLIN_YIELD_SOURCE = new FactSource(
            "DS-BER-05",
            BERLIN_SOURCE.license(),
            Optional.of("Geoportal Berlin / Geothermisches Potenzial (Umweltatlas)"),
            new DataDate(LocalDate.of(2026, 12, 25), DataDateKind.IMPORT_DATE));
    private static final FactSourceResponse BERLIN_YIELD_SOURCE_RESPONSE = new FactSourceResponse(
            "DS-BER-05",
            "Geoportal Berlin / Geothermisches Potenzial (Umweltatlas)",
            "Datenlizenz Deutschland – Zero – Version 2.0",
            "https://www.govdata.de/dl-de/zero-2-0",
            LocalDate.of(2026, 12, 25),
            DataDateKind.IMPORT_DATE);
    private static final GroundSourceYieldResponse NO_YIELD =
            new GroundSourceYieldResponse(FactStatus.NO_INFORMATION, null, null, null, null, null);
    private static final FactSource HAMBURG_HEATING_MIX_SOURCE = new FactSource(
            "DS-HH-01",
            BERLIN_SOURCE.license(),
            Optional.of("Freie und Hansestadt Hamburg / Aktuelle Wärmeversorgung"),
            new DataDate(LocalDate.of(2026, 12, 25), DataDateKind.IMPORT_DATE));
    private static final FactSourceResponse HAMBURG_HEATING_MIX_SOURCE_RESPONSE = new FactSourceResponse(
            "DS-HH-01",
            "Freie und Hansestadt Hamburg / Aktuelle Wärmeversorgung",
            "Datenlizenz Deutschland – Zero – Version 2.0",
            "https://www.govdata.de/dl-de/zero-2-0",
            LocalDate.of(2026, 12, 25),
            DataDateKind.IMPORT_DATE);
    private static final HeatingMixResponse NO_HEATING_MIX =
            new HeatingMixResponse(FactStatus.NO_INFORMATION, null, null, null, null, null, null, null);
    private static final HeatPumpPotentialResponse NO_POTENTIAL =
            new HeatPumpPotentialResponse(FactStatus.NO_INFORMATION, null, null, null);

    private final BuildingCheckResponseMapper mapper = new BuildingCheckResponseMapper();

    @Test
    void given_both_heat_pump_types_when_mapping_then_each_has_its_own_field_and_the_Berlin_facts_are_absent() {
        BuildingCheckLookupResponse response = mapper.toResponse(hamburg(
                potential(HeatPumpType.GROUND_SOURCE, 64, FactRelation.CONTAINS),
                potential(HeatPumpType.AIR_SOURCE, 81, FactRelation.NEAREST)));

        assertThat(response)
                .isEqualTo(new BuildingCheckLookupResponse(
                        City.HAMBURG,
                        new HeatPumpPotentialResponse(
                                FactStatus.AVAILABLE, 64, FactRelation.CONTAINS, HAMBURG_SOURCE_RESPONSE),
                        new HeatPumpPotentialResponse(
                                FactStatus.AVAILABLE, 81, FactRelation.NEAREST, HAMBURG_SOURCE_RESPONSE),
                        NO_HEATING_MIX,
                        null,
                        null,
                        null,
                        null,
                        NO_SOLAR_POTENTIAL,
                        null));
    }

    @Test
    void given_type_and_age_when_mapping_then_each_has_its_own_field_and_the_Hamburg_facts_are_absent() {
        BuildingCheckLookupResponse response = mapper.toResponse(berlin(
                type(BuildingTypeCategory.APARTMENT_BUILDING, FactRelation.NEAREST),
                age(BuildingAgeClass.FROM_1919_TO_1948, FactRelation.CONTAINS)));

        assertThat(response)
                .isEqualTo(new BuildingCheckLookupResponse(
                        City.BERLIN,
                        null,
                        null,
                        null,
                        new BuildingTypeResponse(
                                FactStatus.AVAILABLE,
                                BuildingTypeCategory.APARTMENT_BUILDING,
                                FactRelation.NEAREST,
                                BERLIN_SOURCE_RESPONSE),
                        new BuildingAgeResponse(
                                FactStatus.AVAILABLE,
                                BuildingAgeClass.FROM_1919_TO_1948,
                                FactRelation.CONTAINS,
                                BERLIN_SOURCE_RESPONSE),
                        NO_PERMISSION,
                        NO_YIELD,
                        NO_SOLAR_POTENTIAL,
                        new HeatPumpHintResponse(
                                HeatPumpHintLevel.MORE_COMPLEX, HeatPumpHintReason.APARTMENTS_OLDER_OR_MIXED_AGE)));
    }

    @Test
    void given_only_one_heat_pump_type_when_mapping_then_the_other_one_is_no_information() {
        BuildingCheckLookupResponse response =
                mapper.toResponse(hamburg(potential(HeatPumpType.AIR_SOURCE, 81, FactRelation.CONTAINS)));

        assertThat(response.heatPumpGroundSource()).isEqualTo(NO_POTENTIAL);
        assertThat(response.heatPumpAirSource().status()).isEqualTo(FactStatus.AVAILABLE);
    }

    @Test
    void given_no_facts_in_Hamburg_when_mapping_then_the_heat_pump_types_and_the_solar_potential_are_no_information() {
        assertThat(mapper.toResponse(hamburg()))
                .isEqualTo(new BuildingCheckLookupResponse(
                        City.HAMBURG,
                        NO_POTENTIAL,
                        NO_POTENTIAL,
                        NO_HEATING_MIX,
                        null,
                        null,
                        null,
                        null,
                        NO_SOLAR_POTENTIAL,
                        null));
    }

    @Test
    void given_no_facts_in_Berlin_when_mapping_then_every_fact_is_no_information() {
        assertThat(mapper.toResponse(berlin()))
                .isEqualTo(new BuildingCheckLookupResponse(
                        City.BERLIN,
                        null,
                        null,
                        null,
                        new BuildingTypeResponse(FactStatus.NO_INFORMATION, null, null, null),
                        new BuildingAgeResponse(FactStatus.NO_INFORMATION, null, null, null),
                        NO_PERMISSION,
                        NO_YIELD,
                        NO_SOLAR_POTENTIAL,
                        new HeatPumpHintResponse(null, HeatPumpHintReason.BUILDING_TYPE_UNKNOWN)));
    }

    /** #108 AC1 and AC4: rules B1 to B4. */
    @ParameterizedTest(name = "{0}, {1}: {3}")
    @CsvSource({
        "DETACHED_HOUSE, SINCE_2020, GOOD_CONDITIONS, HOUSES_FROM_1979",
        "TERRACED_HOUSE, BEFORE_1919, GOOD_CONDITIONS, HOUSES_OLDER_OR_MIXED_AGE",
        "APARTMENT_BUILDING, FROM_1979_TO_1990, POSSIBLE, APARTMENTS_FROM_1979",
        "LARGE_APARTMENT_BUILDING, MIXED, MORE_COMPLEX, APARTMENTS_OLDER_OR_MIXED_AGE"
    })
    void given_a_type_and_age_with_a_level_when_mapping_then_the_hint_has_level_and_reason(
            BuildingTypeCategory type, BuildingAgeClass age, HeatPumpHintLevel level, HeatPumpHintReason reason) {
        BuildingCheckLookupResponse response =
                mapper.toResponse(berlin(type(type, FactRelation.CONTAINS), age(age, FactRelation.CONTAINS)));

        assertThat(response.heatPumpHint()).isEqualTo(new HeatPumpHintResponse(level, reason));
    }

    /** #108 AC2 and AC4: rules B5 to B7. */
    @ParameterizedTest(name = "{0}, {1}: {2}")
    @CsvSource({
        "NON_RESIDENTIAL_BUILDING, SINCE_2020, NON_RESIDENTIAL_BUILDINGS",
        "UNKNOWN, SINCE_2020, BUILDING_TYPE_UNKNOWN",
        "DETACHED_HOUSE, NO_RESIDENTIAL_BUILDINGS, BUILDING_AGE_UNKNOWN"
    })
    void given_a_type_and_age_without_a_level_when_mapping_then_the_hint_has_only_the_reason(
            BuildingTypeCategory type, BuildingAgeClass age, HeatPumpHintReason reason) {
        BuildingCheckLookupResponse response =
                mapper.toResponse(berlin(type(type, FactRelation.CONTAINS), age(age, FactRelation.CONTAINS)));

        assertThat(response.heatPumpHint()).isEqualTo(new HeatPumpHintResponse(null, reason));
    }

    @Test
    void given_a_share_of_0_percent_when_mapping_then_it_is_available() {
        BuildingCheckLookupResponse response =
                mapper.toResponse(hamburg(potential(HeatPumpType.GROUND_SOURCE, 0, FactRelation.CONTAINS)));

        assertThat(response.heatPumpGroundSource().status()).isEqualTo(FactStatus.AVAILABLE);
        assertThat(response.heatPumpGroundSource().buildingSharePercent()).isZero();
    }

    /** Decision 3: also {@code UNKNOWN} is a value of the source. */
    @ParameterizedTest
    @EnumSource(BuildingTypeCategory.class)
    void given_any_building_type_when_mapping_then_it_is_available_with_its_category(BuildingTypeCategory category) {
        BuildingTypeResponse response =
                mapper.toResponse(berlin(type(category, FactRelation.CONTAINS))).buildingType();

        assertThat(response.status()).isEqualTo(FactStatus.AVAILABLE);
        assertThat(response.category()).isEqualTo(category);
    }

    /** Decision 3: also {@code MIXED} and {@code NO_RESIDENTIAL_BUILDINGS} are values of the source. */
    @ParameterizedTest
    @EnumSource(BuildingAgeClass.class)
    void given_any_age_class_when_mapping_then_it_is_available_with_its_class(BuildingAgeClass ageClass) {
        BuildingAgeResponse response =
                mapper.toResponse(berlin(age(ageClass, FactRelation.CONTAINS))).buildingAge();

        assertThat(response.status()).isEqualTo(FactStatus.AVAILABLE);
        assertThat(response.ageClass()).isEqualTo(ageClass);
    }

    /** #114 AC1, AC2, AC4 and AC8: also {@code WATER} is a value of the source. */
    @ParameterizedTest
    @EnumSource(GeothermalPermissionType.class)
    void given_any_geothermal_permission_when_mapping_then_it_is_available_with_its_type_and_source(
            GeothermalPermissionType type) {
        BuildingCheckLookupResponse response = mapper.toResponse(berlin(permission(type, FactRelation.CONTAINS)));

        assertThat(response.geothermalPermission())
                .isEqualTo(new GeothermalPermissionResponse(
                        FactStatus.AVAILABLE, type, FactRelation.CONTAINS, BERLIN_GEOTHERMAL_SOURCE_RESPONSE));
    }

    /** #114 AC1 and AC2. */
    @Test
    void given_a_geothermal_permission_of_the_nearest_area_when_mapping_then_the_relation_is_nearest() {
        BuildingCheckLookupResponse response =
                mapper.toResponse(berlin(permission(GeothermalPermissionType.NOT_PERMITTED, FactRelation.NEAREST)));

        assertThat(response.geothermalPermission())
                .isEqualTo(new GeothermalPermissionResponse(
                        FactStatus.AVAILABLE,
                        GeothermalPermissionType.NOT_PERMITTED,
                        FactRelation.NEAREST,
                        BERLIN_GEOTHERMAL_SOURCE_RESPONSE));
    }

    /** #114 AC5. */
    @ParameterizedTest
    @EnumSource(GeothermalPermissionType.class)
    void given_any_geothermal_permission_when_mapping_then_the_other_fields_are_the_same_as_without_it(
            GeothermalPermissionType type) {
        LookedUpFact buildingType = type(BuildingTypeCategory.DETACHED_HOUSE, FactRelation.CONTAINS);
        LookedUpFact buildingAge = age(BuildingAgeClass.SINCE_2020, FactRelation.CONTAINS);

        BuildingCheckLookupResponse without = mapper.toResponse(berlin(buildingType, buildingAge));
        BuildingCheckLookupResponse with =
                mapper.toResponse(berlin(buildingType, buildingAge, permission(type, FactRelation.CONTAINS)));

        assertThat(with.heatPumpHint())
                .isEqualTo(new HeatPumpHintResponse(
                        HeatPumpHintLevel.GOOD_CONDITIONS, HeatPumpHintReason.HOUSES_FROM_1979));
        assertThat(with)
                .usingRecursiveComparison()
                .ignoringFields("geothermalPermission")
                .isEqualTo(without);
    }

    /** #141 criteria 1, 4 and 5. */
    @ParameterizedTest(name = "monument {0}")
    @ValueSource(booleans = {true, false})
    void given_a_building_with_a_suitable_roof_when_mapping_then_power_area_monument_link_and_source_are_given(
            boolean monument) {
        BuildingCheckLookupResponse response = mapper.toResponse(berlin(
                solar(new SolarCapacity(12.0, Optional.of(82.4)), Optional.of(monument), Optional.of(CALCULATOR_URL))));

        assertThat(response.solarPotential())
                .isEqualTo(new SolarPotentialResponse(
                        FactStatus.AVAILABLE,
                        true,
                        12.0,
                        82.4,
                        monument,
                        "https://solarrechner.berlin.de/solarrechner?g=52.5,%2013.6",
                        null,
                        null,
                        null,
                        BERLIN_SOLAR_SOURCE_RESPONSE));
    }

    /** #141 criterion 2: 0 modules means no suitable roof area, also with a small area above 0. */
    @ParameterizedTest(name = "area {0}")
    @ValueSource(doubles = {0.0, 6.0})
    void given_a_building_with_0_modules_when_mapping_then_there_is_no_suitable_roof_and_no_number(double area) {
        BuildingCheckLookupResponse response = mapper.toResponse(berlin(
                solar(new SolarCapacity(0.0, Optional.of(area)), Optional.of(true), Optional.of(CALCULATOR_URL))));

        assertThat(response.solarPotential())
                .isEqualTo(new SolarPotentialResponse(
                        FactStatus.AVAILABLE,
                        false,
                        null,
                        null,
                        true,
                        CALCULATOR_URL.toString(),
                        null,
                        null,
                        null,
                        BERLIN_SOLAR_SOURCE_RESPONSE));
    }

    /** #141 criterion 4: a missing monument value is not the same as false. */
    @Test
    void given_a_building_without_monument_value_and_link_when_mapping_then_both_are_absent() {
        BuildingCheckLookupResponse response = mapper.toResponse(
                berlin(solar(new SolarCapacity(0.4, Optional.of(2.8)), Optional.empty(), Optional.empty())));

        assertThat(response.solarPotential())
                .isEqualTo(new SolarPotentialResponse(
                        FactStatus.AVAILABLE,
                        true,
                        0.4,
                        2.8,
                        null,
                        null,
                        null,
                        null,
                        null,
                        BERLIN_SOLAR_SOURCE_RESPONSE));
    }

    /** #141 criterion 6. */
    @Test
    void given_a_solar_potential_when_mapping_then_the_other_fields_are_the_same_as_without_it() {
        LookedUpFact buildingType = type(BuildingTypeCategory.DETACHED_HOUSE, FactRelation.CONTAINS);
        LookedUpFact buildingAge = age(BuildingAgeClass.SINCE_2020, FactRelation.CONTAINS);
        LookedUpFact solarPotential =
                solar(new SolarCapacity(12.0, Optional.of(82.4)), Optional.of(true), Optional.empty());

        BuildingCheckLookupResponse without = mapper.toResponse(berlin(buildingType, buildingAge));
        BuildingCheckLookupResponse with = mapper.toResponse(berlin(buildingType, buildingAge, solarPotential));

        assertThat(with.heatPumpHint())
                .isEqualTo(new HeatPumpHintResponse(
                        HeatPumpHintLevel.GOOD_CONDITIONS, HeatPumpHintReason.HOUSES_FROM_1979));
        assertThat(with)
                .usingRecursiveComparison()
                .ignoringFields("solarPotential")
                .isEqualTo(without);
    }

    /** #147 criterion 1: Hamburg gives no monument value, so the field is absent and not false. */
    @Test
    void given_a_Hamburg_building_with_a_suitable_roof_when_mapping_then_only_monument_and_note_are_absent() {
        BuildingCheckLookupResponse response =
                mapper.toResponse(hamburg(hamburgSolar(new SolarCapacity(12.5, Optional.of(82.4)), Optional.empty())));

        assertThat(response.solarPotential())
                .isEqualTo(new SolarPotentialResponse(
                        FactStatus.AVAILABLE,
                        true,
                        12.5,
                        82.4,
                        null,
                        HAMBURG_CALCULATOR_URL.toString(),
                        null,
                        null,
                        null,
                        HAMBURG_SOLAR_SOURCE_RESPONSE));
    }

    /** #147 criterion 3: the power without the area, and the code of the note. */
    @Test
    void given_a_Hamburg_building_with_a_note_when_mapping_then_the_note_is_given_and_the_area_is_absent() {
        BuildingCheckLookupResponse response = mapper.toResponse(hamburg(hamburgSolar(
                new SolarCapacity(12.5, Optional.empty()), Optional.of(SolarNote.AREA_CONTRADICTS_POWER))));

        assertThat(response.solarPotential())
                .isEqualTo(new SolarPotentialResponse(
                        FactStatus.AVAILABLE,
                        true,
                        12.5,
                        null,
                        null,
                        HAMBURG_CALCULATOR_URL.toString(),
                        SolarNote.AREA_CONTRADICTS_POWER,
                        null,
                        null,
                        HAMBURG_SOLAR_SOURCE_RESPONSE));
    }

    /** #147: a missing area alone is no reason for a note. */
    @Test
    void given_a_Hamburg_building_without_area_and_note_when_mapping_then_both_are_absent() {
        SolarPotentialResponse solarPotential = mapper.toResponse(
                        hamburg(hamburgSolar(new SolarCapacity(12.5, Optional.empty()), Optional.empty())))
                .solarPotential();

        assertThat(solarPotential.peakPowerKilowatts()).isEqualTo(12.5);
        assertThat(solarPotential.suitableAreaSquareMetres()).isNull();
        assertThat(solarPotential.note()).isNull();
    }

    /** #147 criterion 2: the note explains the shown power, so without a suitable roof there is none. */
    @Test
    void given_a_Hamburg_building_without_a_suitable_roof_when_mapping_then_there_is_no_number_and_no_note() {
        BuildingCheckLookupResponse response = mapper.toResponse(hamburg(
                hamburgSolar(new SolarCapacity(0.0, Optional.of(9.5)), Optional.of(SolarNote.AREA_CONTRADICTS_POWER))));

        assertThat(response.solarPotential())
                .isEqualTo(new SolarPotentialResponse(
                        FactStatus.AVAILABLE,
                        false,
                        null,
                        null,
                        null,
                        HAMBURG_CALCULATOR_URL.toString(),
                        null,
                        null,
                        null,
                        HAMBURG_SOLAR_SOURCE_RESPONSE));
    }

    // --- roof sides and yearly yield (#193, US-308) ---

    /**
     * Criteria 1 to 3: two southern sides form one group, the largest share comes first, and the flat group has neither
     * direction nor rating. The yield uses the 12.5 kWp of the building, not the 10 kWp of its sides.
     */
    @Test
    void given_a_Hamburg_building_with_several_roof_sides_when_mapping_then_groups_and_yearly_yield_are_given() {
        BuildingCheckLookupResponse response = mapper.toResponse(hamburg(hamburgSolarWithSides(
                new RoofSide(3.0, 760.0, 30.0, Optional.of(90.0)),
                new RoofSide(4.0, 940.0, 35.4, Optional.of(180.0)),
                new RoofSide(1.0, 900.0, 2.0, Optional.empty()),
                new RoofSide(2.0, 910.0, 28.2, Optional.of(170.0)))));

        assertThat(response.solarPotential())
                .isEqualTo(new SolarPotentialResponse(
                        FactStatus.AVAILABLE,
                        true,
                        12.5,
                        82.4,
                        null,
                        HAMBURG_CALCULATOR_URL.toString(),
                        null,
                        new YearlySolarYieldResponse(9300, 12600),
                        List.of(
                                new RoofSideGroupResponse(CompassDirection.SOUTH, 28, 35, 60, RoofRating.VERY_GOOD),
                                new RoofSideGroupResponse(CompassDirection.EAST, 30, 30, 30, RoofRating.GOOD),
                                new RoofSideGroupResponse(null, 2, 2, 10, null)),
                        HAMBURG_SOLAR_SOURCE_RESPONSE));
    }

    /** Criterion 4: without stored sides both fields are absent and not empty. */
    @Test
    void given_a_Hamburg_building_without_roof_sides_when_mapping_then_yearly_yield_and_groups_are_absent() {
        SolarPotentialResponse solarPotential =
                mapper.toResponse(hamburg(hamburgSolarWithSides())).solarPotential();

        assertThat(solarPotential.peakPowerKilowatts()).isEqualTo(12.5);
        assertThat(solarPotential.yearlyYield()).isNull();
        assertThat(solarPotential.roofSides()).isNull();
    }

    /** #147: the heat pump section and its rules are unchanged. */
    @Test
    void given_a_Hamburg_solar_potential_when_mapping_then_the_other_fields_are_the_same_as_without_it() {
        LookedUpFact groundSource = potential(HeatPumpType.GROUND_SOURCE, 64, FactRelation.CONTAINS);
        LookedUpFact airSource = potential(HeatPumpType.AIR_SOURCE, 81, FactRelation.NEAREST);

        BuildingCheckLookupResponse with = mapper.toResponse(hamburg(
                groundSource, airSource, hamburgSolar(new SolarCapacity(12.5, Optional.of(82.4)), Optional.empty())));

        assertThat(with)
                .usingRecursiveComparison()
                .ignoringFields("solarPotential")
                .isEqualTo(mapper.toResponse(hamburg(groundSource, airSource)));
    }

    /** US-307 AC1 and AC3; depth and hours differ from the import, so constants in the mapper would be seen. */
    @ParameterizedTest
    @EnumSource(GroundSourceYieldClass.class)
    void given_any_ground_source_yield_when_mapping_then_it_has_class_depth_hours_relation_and_source(
            GroundSourceYieldClass yieldClass) {
        LookedUpFact groundSourceYield = new LookedUpFact(
                new GroundSourceYield(Optional.of(yieldClass), 80, 1800), FactRelation.CONTAINS, BERLIN_YIELD_SOURCE);

        assertThat(mapper.toResponse(berlin(groundSourceYield)).groundSourceYield())
                .isEqualTo(new GroundSourceYieldResponse(
                        FactStatus.AVAILABLE,
                        yieldClass,
                        80,
                        1800,
                        FactRelation.CONTAINS,
                        BERLIN_YIELD_SOURCE_RESPONSE));
    }

    /** #142: each fact has its own relation. */
    @Test
    void given_a_yield_of_the_nearest_area_when_mapping_then_only_its_relation_is_nearest() {
        BuildingCheckLookupResponse response = mapper.toResponse(berlin(
                permission(GeothermalPermissionType.NO_FURTHER_MEASURES, FactRelation.CONTAINS),
                groundYield(FactRelation.NEAREST)));

        assertThat(response.groundSourceYield().relation()).isEqualTo(FactRelation.NEAREST);
        assertThat(response.geothermalPermission().relation()).isEqualTo(FactRelation.CONTAINS);
    }

    /** US-307 AC2: the API returns both facts, whatever the permission is; the frontend decides on the display. */
    @ParameterizedTest
    @EnumSource(GeothermalPermissionType.class)
    void given_a_yield_with_any_permission_when_mapping_then_every_other_field_is_the_same_as_without_the_yield(
            GeothermalPermissionType type) {
        LookedUpFact buildingType = type(BuildingTypeCategory.DETACHED_HOUSE, FactRelation.CONTAINS);
        LookedUpFact buildingAge = age(BuildingAgeClass.SINCE_2020, FactRelation.CONTAINS);
        LookedUpFact permission = permission(type, FactRelation.CONTAINS);
        LookedUpFact solarPotential =
                solar(new SolarCapacity(12.0, Optional.of(82.4)), Optional.of(true), Optional.empty());

        BuildingCheckLookupResponse without =
                mapper.toResponse(berlin(buildingType, buildingAge, permission, solarPotential));
        BuildingCheckLookupResponse with = mapper.toResponse(
                berlin(buildingType, buildingAge, permission, solarPotential, groundYield(FactRelation.CONTAINS)));

        assertThat(without.groundSourceYield()).isEqualTo(NO_YIELD);
        assertThat(with.groundSourceYield().yieldClass()).isEqualTo(GroundSourceYieldClass.FROM_30_TO_35);
        assertThat(with.heatPumpHint())
                .isEqualTo(new HeatPumpHintResponse(
                        HeatPumpHintLevel.GOOD_CONDITIONS, HeatPumpHintReason.HOUSES_FROM_1979));
        assertThat(with)
                .usingRecursiveComparison()
                .ignoringFields("groundSourceYield")
                .isEqualTo(without);
    }

    /**
     * US-304 AC1, #111 AC5: five different shares show that none is swapped; 0 and 100 percent unknown are values; a sum
     * of 99 is not corrected.
     */
    @ParameterizedTest(name = "heat network {0}, electric {1}, biogenic {2}, fossil {3}, unknown {4}")
    @CsvSource({"35, 21, 4, 30, 10", "0, 0, 0, 100, 0", "0, 0, 0, 0, 100", "33, 33, 33, 0, 0"})
    void given_heating_shares_when_mapping_then_each_reaches_its_own_field_as_delivered(
            int heatNetwork, int electric, int biogenic, int fossil, int unknown) {
        HeatingShares shares = new HeatingShares(heatNetwork, electric, biogenic, fossil, unknown);

        BuildingCheckLookupResponse response = mapper.toResponse(hamburg(heatingMix(shares, FactRelation.CONTAINS)));

        assertThat(response.heatingMix())
                .isEqualTo(new HeatingMixResponse(
                        FactStatus.AVAILABLE,
                        heatNetwork,
                        electric,
                        biogenic,
                        fossil,
                        unknown,
                        FactRelation.CONTAINS,
                        HAMBURG_HEATING_MIX_SOURCE_RESPONSE));
    }

    /** #111: each fact has its own relation and source, and the heat pump potentials stay the same. */
    @Test
    void given_a_heating_mix_of_the_nearest_area_when_mapping_then_only_its_field_changes() {
        LookedUpFact groundSource = potential(HeatPumpType.GROUND_SOURCE, 64, FactRelation.CONTAINS);
        LookedUpFact airSource = potential(HeatPumpType.AIR_SOURCE, 81, FactRelation.CONTAINS);
        LookedUpFact heatingMix = heatingMix(new HeatingShares(35, 21, 4, 30, 10), FactRelation.NEAREST);

        BuildingCheckLookupResponse without = mapper.toResponse(hamburg(groundSource, airSource));
        BuildingCheckLookupResponse with = mapper.toResponse(hamburg(groundSource, airSource, heatingMix));

        assertThat(with.heatingMix().relation()).isEqualTo(FactRelation.NEAREST);
        assertThat(with.heatingMix().source()).isEqualTo(HAMBURG_HEATING_MIX_SOURCE_RESPONSE);
        assertThat(with).usingRecursiveComparison().ignoringFields("heatingMix").isEqualTo(without);
    }

    /** US-304 AC3. */
    @Test
    void given_Hamburg_without_a_heating_mix_when_mapping_then_it_has_only_the_status() {
        BuildingCheckLookupResponse response =
                mapper.toResponse(hamburg(potential(HeatPumpType.GROUND_SOURCE, 64, FactRelation.CONTAINS)));

        assertThat(response.heatingMix()).isEqualTo(NO_HEATING_MIX);
    }

    /** #111 AC4. */
    @Test
    void given_Berlin_when_mapping_then_there_is_no_heating_mix() {
        BuildingCheckLookupResponse response =
                mapper.toResponse(berlin(type(BuildingTypeCategory.DETACHED_HOUSE, FactRelation.CONTAINS)));

        assertThat(response.heatingMix()).isNull();
    }

    private static LookedUpFact heatingMix(HeatingShares shares, FactRelation relation) {
        return new LookedUpFact(new HeatingMix(Optional.of(shares)), relation, HAMBURG_HEATING_MIX_SOURCE);
    }

    private static LookedUpFact groundYield(FactRelation relation) {
        return new LookedUpFact(
                new GroundSourceYield(Optional.of(GroundSourceYieldClass.FROM_30_TO_35), 100, 2400),
                relation,
                BERLIN_YIELD_SOURCE);
    }

    private static BuildingCheckResult hamburg(LookedUpFact... facts) {
        return new BuildingCheckResult(City.HAMBURG, List.of(facts));
    }

    private static BuildingCheckResult berlin(LookedUpFact... facts) {
        return new BuildingCheckResult(City.BERLIN, List.of(facts));
    }

    private static LookedUpFact potential(HeatPumpType type, int sharePercent, FactRelation relation) {
        BuildingCheckFact fact = new HeatPumpPotential(type, OptionalInt.of(sharePercent));
        return new LookedUpFact(fact, relation, HAMBURG_SOURCE);
    }

    private static LookedUpFact type(BuildingTypeCategory category, FactRelation relation) {
        return new LookedUpFact(new BuildingType(Optional.of(category)), relation, BERLIN_SOURCE);
    }

    private static LookedUpFact permission(GeothermalPermissionType type, FactRelation relation) {
        return new LookedUpFact(new GeothermalPermission(Optional.of(type)), relation, BERLIN_GEOTHERMAL_SOURCE);
    }

    private static LookedUpFact solar(SolarCapacity capacity, Optional<Boolean> monument, Optional<URI> calculatorUrl) {
        return new LookedUpFact(
                new SolarPotential(Optional.of(capacity), monument, calculatorUrl, Optional.empty()),
                FactRelation.CONTAINS,
                BERLIN_SOLAR_SOURCE);
    }

    private static LookedUpFact hamburgSolar(SolarCapacity capacity, Optional<SolarNote> note) {
        return new LookedUpFact(
                new SolarPotential(Optional.of(capacity), Optional.empty(), Optional.of(HAMBURG_CALCULATOR_URL), note),
                FactRelation.CONTAINS,
                HAMBURG_SOLAR_SOURCE);
    }

    private static LookedUpFact hamburgSolarWithSides(RoofSide... sides) {
        SolarCapacity capacity = new SolarCapacity(12.5, Optional.of(82.4));
        SolarPotential potential = new SolarPotential(
                Optional.of(capacity),
                Optional.empty(),
                Optional.of(HAMBURG_CALCULATOR_URL),
                Optional.empty(),
                List.of(sides));
        return new LookedUpFact(potential, FactRelation.CONTAINS, HAMBURG_SOLAR_SOURCE);
    }

    private static LookedUpFact age(BuildingAgeClass ageClass, FactRelation relation) {
        return new LookedUpFact(new BuildingAge(Optional.of(ageClass)), relation, BERLIN_SOURCE);
    }
}
