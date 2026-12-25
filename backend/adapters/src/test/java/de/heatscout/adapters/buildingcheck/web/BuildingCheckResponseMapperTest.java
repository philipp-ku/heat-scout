package de.heatscout.adapters.buildingcheck.web;

import static org.assertj.core.api.Assertions.assertThat;

import de.heatscout.domain.buildingcheck.BuildingCheckResult;
import de.heatscout.domain.buildingcheck.FactRelation;
import de.heatscout.domain.buildingcheck.FactSource;
import de.heatscout.domain.buildingcheck.LookedUpFact;
import de.heatscout.domain.shared.DataDate;
import de.heatscout.domain.shared.DataDateKind;
import de.heatscout.domain.shared.License;
import de.heatscout.domain.shared.buildingcheck.BuildingAge;
import de.heatscout.domain.shared.buildingcheck.BuildingAgeClass;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckFact;
import de.heatscout.domain.shared.buildingcheck.BuildingType;
import de.heatscout.domain.shared.buildingcheck.BuildingTypeCategory;
import de.heatscout.domain.shared.buildingcheck.HeatPumpPotential;
import de.heatscout.domain.shared.buildingcheck.HeatPumpType;
import de.heatscout.domain.shared.heatsupply.City;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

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
                        null,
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
                        new BuildingTypeResponse(
                                FactStatus.AVAILABLE,
                                BuildingTypeCategory.APARTMENT_BUILDING,
                                FactRelation.NEAREST,
                                BERLIN_SOURCE_RESPONSE),
                        new BuildingAgeResponse(
                                FactStatus.AVAILABLE,
                                BuildingAgeClass.FROM_1919_TO_1948,
                                FactRelation.CONTAINS,
                                BERLIN_SOURCE_RESPONSE)));
    }

    @Test
    void given_only_one_heat_pump_type_when_mapping_then_the_other_one_is_no_information() {
        BuildingCheckLookupResponse response =
                mapper.toResponse(hamburg(potential(HeatPumpType.AIR_SOURCE, 81, FactRelation.CONTAINS)));

        assertThat(response.heatPumpGroundSource()).isEqualTo(NO_POTENTIAL);
        assertThat(response.heatPumpAirSource().status()).isEqualTo(FactStatus.AVAILABLE);
    }

    @Test
    void given_no_facts_in_Hamburg_when_mapping_then_both_heat_pump_types_are_no_information() {
        assertThat(mapper.toResponse(hamburg()))
                .isEqualTo(new BuildingCheckLookupResponse(City.HAMBURG, NO_POTENTIAL, NO_POTENTIAL, null, null));
    }

    @Test
    void given_no_facts_in_Berlin_when_mapping_then_type_and_age_are_no_information() {
        assertThat(mapper.toResponse(berlin()))
                .isEqualTo(new BuildingCheckLookupResponse(
                        City.BERLIN,
                        null,
                        null,
                        new BuildingTypeResponse(FactStatus.NO_INFORMATION, null, null, null),
                        new BuildingAgeResponse(FactStatus.NO_INFORMATION, null, null, null)));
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

    private static LookedUpFact age(BuildingAgeClass ageClass, FactRelation relation) {
        return new LookedUpFact(new BuildingAge(Optional.of(ageClass)), relation, BERLIN_SOURCE);
    }
}
