package de.myheatplan.domain.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;
import org.junit.jupiter.params.provider.MethodSource;

/** Rules B1 to B7 of the heat pump hint (R-013, #108 AC1 to AC3). */
class HeatPumpHintRuleTest {

    private static final String MISSING = "(missing)";

    /** The rule that applies to every combination of age class (row) and building type (column). */
    private static final String EXPECTED_RULES = """
            age \\ type              DETACHED_HOUSE TERRACED_HOUSE APARTMENT_BUILDING LARGE_APARTMENT_BUILDING NON_RESIDENTIAL_BUILDING UNKNOWN (missing)
            BEFORE_1919              B2             B2             B4                 B4                       B5                       B6      B6
            FROM_1919_TO_1948        B2             B2             B4                 B4                       B5                       B6      B6
            FROM_1949_TO_1978        B2             B2             B4                 B4                       B5                       B6      B6
            FROM_1979_TO_1990        B1             B1             B3                 B3                       B5                       B6      B6
            FROM_1991_TO_2000        B1             B1             B3                 B3                       B5                       B6      B6
            FROM_2001_TO_2010        B1             B1             B3                 B3                       B5                       B6      B6
            FROM_2011_TO_2019        B1             B1             B3                 B3                       B5                       B6      B6
            SINCE_2020               B1             B1             B3                 B3                       B5                       B6      B6
            MIXED                    B2             B2             B4                 B4                       B5                       B6      B6
            NO_RESIDENTIAL_BUILDINGS B7             B7             B7                 B7                       B5                       B6      B6
            (missing)                B7             B7             B7                 B7                       B5                       B6      B6
            """;

    private static final Map<String, HeatPumpHintReason> REASON_OF_RULE = Map.of(
            "B1", HeatPumpHintReason.HOUSES_FROM_1979,
            "B2", HeatPumpHintReason.HOUSES_OLDER_OR_MIXED_AGE,
            "B3", HeatPumpHintReason.APARTMENTS_FROM_1979,
            "B4", HeatPumpHintReason.APARTMENTS_OLDER_OR_MIXED_AGE,
            "B5", HeatPumpHintReason.NON_RESIDENTIAL_BUILDINGS,
            "B6", HeatPumpHintReason.BUILDING_TYPE_UNKNOWN,
            "B7", HeatPumpHintReason.BUILDING_AGE_UNKNOWN);

    // --- all combinations ---

    @ParameterizedTest(name = "{0}")
    @MethodSource("expectedRules")
    void given_any_combination_of_type_and_age_when_deriving_then_the_reason_is_the_one_of_the_table(Expected row) {
        assertThat(HeatPumpHintRule.reasonFor(row.type(), row.age())).isEqualTo(row.reason());
    }

    /** Also fails if a source value is added to one of the enums without a decision about its rule. */
    @Test
    void the_table_covers_all_77_combinations_exactly_once() {
        List<List<Optional<?>>> allCombinations = new ArrayList<>();
        for (Optional<BuildingTypeCategory> type : valuesOrMissing(BuildingTypeCategory.values())) {
            for (Optional<BuildingAgeClass> age : valuesOrMissing(BuildingAgeClass.values())) {
                allCombinations.add(List.of(type, age));
            }
        }

        assertThat(allCombinations).hasSize(77);
        assertThat(expectedRules().map(row -> List.<Optional<?>>of(row.type(), row.age())))
                .containsExactlyInAnyOrderElementsOf(allCombinations);
    }

    // --- one test per rule ---

    @Test
    void B1_given_houses_from_1979_on_when_deriving_then_the_reason_is_houses_from_1979() {
        assertThat(reasonFor(BuildingTypeCategory.DETACHED_HOUSE, BuildingAgeClass.SINCE_2020))
                .isEqualTo(HeatPumpHintReason.HOUSES_FROM_1979);
    }

    @Test
    void B2_given_older_houses_when_deriving_then_the_reason_is_older_houses() {
        assertThat(reasonFor(BuildingTypeCategory.TERRACED_HOUSE, BuildingAgeClass.BEFORE_1919))
                .isEqualTo(HeatPumpHintReason.HOUSES_OLDER_OR_MIXED_AGE);
    }

    @Test
    void B3_given_apartment_buildings_from_1979_on_when_deriving_then_the_reason_is_apartments_from_1979() {
        assertThat(reasonFor(BuildingTypeCategory.APARTMENT_BUILDING, BuildingAgeClass.FROM_1991_TO_2000))
                .isEqualTo(HeatPumpHintReason.APARTMENTS_FROM_1979);
    }

    @Test
    void B4_given_older_apartment_buildings_when_deriving_then_the_reason_is_older_apartments() {
        assertThat(reasonFor(BuildingTypeCategory.LARGE_APARTMENT_BUILDING, BuildingAgeClass.FROM_1919_TO_1948))
                .isEqualTo(HeatPumpHintReason.APARTMENTS_OLDER_OR_MIXED_AGE);
    }

    @Test
    void B5_given_non_residential_buildings_without_age_when_deriving_then_the_reason_is_non_residential() {
        assertThat(HeatPumpHintRule.reasonFor(
                        Optional.of(BuildingTypeCategory.NON_RESIDENTIAL_BUILDING), Optional.empty()))
                .isEqualTo(HeatPumpHintReason.NON_RESIDENTIAL_BUILDINGS);
    }

    @Test
    void B6_given_a_missing_type_with_an_age_when_deriving_then_the_reason_is_the_unknown_type() {
        assertThat(HeatPumpHintRule.reasonFor(Optional.empty(), Optional.of(BuildingAgeClass.SINCE_2020)))
                .isEqualTo(HeatPumpHintReason.BUILDING_TYPE_UNKNOWN);
    }

    @ParameterizedTest
    @EnumSource(
            mode = Mode.EXCLUDE,
            names = {"NON_RESIDENTIAL_BUILDING", "UNKNOWN"})
    void B7_given_residential_buildings_without_a_usable_age_when_deriving_then_the_reason_is_the_unknown_age(
            BuildingTypeCategory type) {
        assertThat(HeatPumpHintRule.reasonFor(Optional.of(type), Optional.empty()))
                .isEqualTo(HeatPumpHintReason.BUILDING_AGE_UNKNOWN);
        assertThat(reasonFor(type, BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS))
                .isEqualTo(HeatPumpHintReason.BUILDING_AGE_UNKNOWN);
    }

    // --- edge cases ---

    @Test
    void given_the_age_classes_around_1978_and_1979_when_deriving_then_the_reason_changes_between_them() {
        assertThat(reasonFor(BuildingTypeCategory.DETACHED_HOUSE, BuildingAgeClass.FROM_1949_TO_1978))
                .isEqualTo(HeatPumpHintReason.HOUSES_OLDER_OR_MIXED_AGE);
        assertThat(reasonFor(BuildingTypeCategory.DETACHED_HOUSE, BuildingAgeClass.FROM_1979_TO_1990))
                .isEqualTo(HeatPumpHintReason.HOUSES_FROM_1979);
        assertThat(reasonFor(BuildingTypeCategory.APARTMENT_BUILDING, BuildingAgeClass.FROM_1949_TO_1978))
                .isEqualTo(HeatPumpHintReason.APARTMENTS_OLDER_OR_MIXED_AGE);
        assertThat(reasonFor(BuildingTypeCategory.APARTMENT_BUILDING, BuildingAgeClass.FROM_1979_TO_1990))
                .isEqualTo(HeatPumpHintReason.APARTMENTS_FROM_1979);
    }

    @Test
    void given_buildings_of_mixed_age_when_deriving_then_they_count_as_older() {
        assertThat(reasonFor(BuildingTypeCategory.DETACHED_HOUSE, BuildingAgeClass.MIXED))
                .isEqualTo(HeatPumpHintReason.HOUSES_OLDER_OR_MIXED_AGE);
        assertThat(reasonFor(BuildingTypeCategory.APARTMENT_BUILDING, BuildingAgeClass.MIXED))
                .isEqualTo(HeatPumpHintReason.APARTMENTS_OLDER_OR_MIXED_AGE);
    }

    @Test
    void given_non_residential_buildings_with_an_age_class_when_deriving_then_the_age_does_not_matter() {
        assertThat(reasonFor(BuildingTypeCategory.NON_RESIDENTIAL_BUILDING, BuildingAgeClass.SINCE_2020))
                .isEqualTo(HeatPumpHintReason.NON_RESIDENTIAL_BUILDINGS);
    }

    @Test
    void given_an_unknown_type_with_an_age_class_when_deriving_then_the_reason_is_the_unknown_type() {
        assertThat(reasonFor(BuildingTypeCategory.UNKNOWN, BuildingAgeClass.SINCE_2020))
                .isEqualTo(HeatPumpHintReason.BUILDING_TYPE_UNKNOWN);
    }

    @Test
    void given_neither_type_nor_age_when_deriving_then_the_reason_is_the_unknown_type() {
        assertThat(HeatPumpHintRule.reasonFor(Optional.empty(), Optional.empty()))
                .isEqualTo(HeatPumpHintReason.BUILDING_TYPE_UNKNOWN);
    }

    @Test
    void given_a_null_argument_when_deriving_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> HeatPumpHintRule.reasonFor(null, Optional.empty()));
        assertThatNullPointerException().isThrownBy(() -> HeatPumpHintRule.reasonFor(Optional.empty(), null));
    }

    // --- helpers ---

    private static HeatPumpHintReason reasonFor(BuildingTypeCategory type, BuildingAgeClass age) {
        return HeatPumpHintRule.reasonFor(Optional.of(type), Optional.of(age));
    }

    /** Reads the cells of {@link #EXPECTED_RULES}; the header line names the building types. */
    static Stream<Expected> expectedRules() {
        List<String> lines = EXPECTED_RULES.lines().toList();
        // The first three words of the header are the label of the table.
        List<String> header = wordsOf(lines.getFirst());
        List<String> types = header.subList(3, header.size());
        List<Expected> expected = new ArrayList<>();
        for (String line : lines.subList(1, lines.size())) {
            List<String> cells = wordsOf(line);
            assertThat(cells).as(line).hasSize(types.size() + 1);
            for (int column = 0; column < types.size(); column++) {
                expected.add(
                        new Expected(types.get(column), cells.getFirst(), REASON_OF_RULE.get(cells.get(column + 1))));
            }
        }
        return expected.stream();
    }

    private static List<String> wordsOf(String line) {
        return List.of(line.trim().split("\\s+"));
    }

    private static <T> List<Optional<T>> valuesOrMissing(T[] values) {
        return Stream.concat(Arrays.stream(values).map(Optional::of), Stream.of(Optional.<T>empty()))
                .toList();
    }

    /** One cell of the table. */
    record Expected(String typeName, String ageName, HeatPumpHintReason reason) {

        Optional<BuildingTypeCategory> type() {
            return typeName.equals(MISSING) ? Optional.empty() : Optional.of(BuildingTypeCategory.valueOf(typeName));
        }

        Optional<BuildingAgeClass> age() {
            return ageName.equals(MISSING) ? Optional.empty() : Optional.of(BuildingAgeClass.valueOf(ageName));
        }
    }
}
