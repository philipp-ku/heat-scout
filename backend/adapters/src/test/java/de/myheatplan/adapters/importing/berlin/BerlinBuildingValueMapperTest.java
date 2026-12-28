package de.myheatplan.adapters.importing.berlin;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Maps the German values of the Berlin building layers (#103, US-302 AC3, AC4 and AC7, R-011). */
class BerlinBuildingValueMapperTest {

    private final BerlinBuildingValueMapper mapper = new BerlinBuildingValueMapper();

    /** All values of {@code ueberwiegendes_bj} found in the service on 2026-12-24. */
    static Stream<Arguments> ageValueTable() {
        return Stream.of(
                Arguments.of("vor1919", BuildingAgeClass.BEFORE_1919),
                Arguments.of("1919-1948", BuildingAgeClass.FROM_1919_TO_1948),
                Arguments.of("1949-1978", BuildingAgeClass.FROM_1949_TO_1978),
                Arguments.of("1979-1990", BuildingAgeClass.FROM_1979_TO_1990),
                Arguments.of("1991-2000", BuildingAgeClass.FROM_1991_TO_2000),
                Arguments.of("2001-2010", BuildingAgeClass.FROM_2001_TO_2010),
                Arguments.of("2011-2019", BuildingAgeClass.FROM_2011_TO_2019),
                Arguments.of("2020 und später", BuildingAgeClass.SINCE_2020),
                Arguments.of("Gemischte Wohnbebauung diverser Baujahre", BuildingAgeClass.MIXED),
                Arguments.of("keine Wohngebäude", BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS));
    }

    /** All values of {@code hauptgebaeudetyp} found in the service on 2026-12-24. */
    static Stream<Arguments> typeValueTable() {
        return Stream.of(
                Arguments.of("EFH", BuildingTypeCategory.DETACHED_HOUSE),
                Arguments.of("RH", BuildingTypeCategory.TERRACED_HOUSE),
                Arguments.of("MFH", BuildingTypeCategory.APARTMENT_BUILDING),
                Arguments.of("GMH", BuildingTypeCategory.LARGE_APARTMENT_BUILDING),
                Arguments.of("NWG", BuildingTypeCategory.NON_RESIDENTIAL_BUILDING),
                Arguments.of("Unbekannt", BuildingTypeCategory.UNKNOWN));
    }

    @ParameterizedTest(name = "{0} is {1}")
    @MethodSource("ageValueTable")
    void given_a_documented_age_value_when_mapped_then_it_is_its_own_age_class(
            String sourceValue, BuildingAgeClass expected) {
        assertThat(mapper.toAgeClass(sourceValue)).contains(expected);
    }

    @ParameterizedTest(name = "{0} is {1}")
    @MethodSource("typeValueTable")
    void given_a_documented_type_value_when_mapped_then_it_is_its_own_category(
            String sourceValue, BuildingTypeCategory expected) {
        assertThat(mapper.toTypeCategory(sourceValue)).contains(expected);
    }

    @Test
    void given_the_documented_values_then_every_age_class_and_category_has_exactly_one_source_value() {
        assertThat(ageValueTable().map(row -> row.get()[1]))
                .containsExactlyInAnyOrder((Object[]) BuildingAgeClass.values());
        assertThat(typeValueTable().map(row -> row.get()[1]))
                .containsExactlyInAnyOrder((Object[]) BuildingTypeCategory.values());
    }

    @ParameterizedTest(name = "age value \"{0}\"")
    @ValueSource(
            strings = {
                "1900-1918",
                "2020",
                "Unbekannt",
                "vor 1919",
                "Vor1919",
                "1919 - 1948",
                "1919–1948",
                "2020 und spaeter",
                "Keine Wohngebäude",
                " vor1919",
                "BEFORE_1919",
                ""
            })
    void given_an_unlisted_age_value_or_another_spelling_when_mapped_then_there_is_no_age_class(String sourceValue) {
        assertThat(mapper.toAgeClass(sourceValue)).isEmpty();
    }

    @ParameterizedTest(name = "type value \"{0}\"")
    @ValueSource(strings = {"DHH", "efh", "Efh", "EFH ", "Einfamilienhaus", "unbekannt", "UNKNOWN", ""})
    void given_an_unlisted_type_value_or_another_spelling_when_mapped_then_there_is_no_category(String sourceValue) {
        assertThat(mapper.toTypeCategory(sourceValue)).isEmpty();
    }

    @ParameterizedTest(name = "age value \"{0}\" as type")
    @MethodSource("ageValueTable")
    void given_an_age_value_when_mapped_as_type_then_there_is_no_category(String ageValue) {
        assertThat(mapper.toTypeCategory(ageValue)).isEmpty();
    }

    @ParameterizedTest(name = "type value \"{0}\" as age")
    @MethodSource("typeValueTable")
    void given_a_type_value_when_mapped_as_age_then_there_is_no_age_class(String typeValue) {
        assertThat(mapper.toAgeClass(typeValue)).isEmpty();
    }
}
