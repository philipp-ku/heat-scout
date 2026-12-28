package de.myheatplan.adapters.importing.berlin;

import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.domain.shared.buildingcheck.GroundSourceYieldClass;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Maps the German values of the Berlin ground-source yield layer (#144 AC2 and AC3, US-307, R-040). */
class BerlinGroundSourceYieldValueMapperTest {

    private final BerlinGroundSourceYieldValueMapper mapper = new BerlinGroundSourceYieldValueMapper();

    /** All classes of {@code entzug} found in the service on 2026-12-25. */
    static Stream<Arguments> valueTable() {
        return Stream.of(
                Arguments.of("≤ 25", GroundSourceYieldClass.UP_TO_25),
                Arguments.of("> 25 - 30", GroundSourceYieldClass.FROM_25_TO_30),
                Arguments.of("> 30 - 35", GroundSourceYieldClass.FROM_30_TO_35),
                Arguments.of("> 35 - 40", GroundSourceYieldClass.FROM_35_TO_40),
                Arguments.of("> 40 - 45", GroundSourceYieldClass.FROM_40_TO_45),
                Arguments.of("> 45", GroundSourceYieldClass.ABOVE_45));
    }

    @ParameterizedTest(name = "{0} is {1}")
    @MethodSource("valueTable")
    void given_a_documented_class_when_mapped_then_it_is_its_own_yield_class(
            String sourceValue, GroundSourceYieldClass expected) {
        assertThat(mapper.toYieldClass(sourceValue)).contains(expected);
    }

    @Test
    void given_the_documented_classes_then_every_yield_class_has_exactly_one_source_value() {
        assertThat(valueTable().map(row -> row.get()[1]))
                .containsExactlyInAnyOrder((Object[]) GroundSourceYieldClass.values());
    }

    @Test
    void given_water_when_mapped_then_there_is_no_yield_class() {
        assertThat(mapper.toYieldClass("Gewässer")).isEmpty();
    }

    @ParameterizedTest(name = "\"{0}\"")
    @ValueSource(
            strings = {
                "<= 25",
                "< 25",
                "≤25",
                "25",
                ">= 30 - 35",
                "≥ 30 - 35",
                ">30 - 35",
                "> 30-35",
                "> 30 – 35",
                "> 30  - 35",
                "30 - 35",
                " > 30 - 35",
                "> 30 - 35 ",
                "> 30 - 40",
                "> 40",
                "> 50",
                "FROM_30_TO_35",
                "unbekannt",
                ""
            })
    void given_another_spacing_or_comparison_or_an_unlisted_text_when_mapped_then_there_is_no_yield_class(
            String sourceValue) {
        assertThat(mapper.toYieldClass(sourceValue)).isEmpty();
    }
}
