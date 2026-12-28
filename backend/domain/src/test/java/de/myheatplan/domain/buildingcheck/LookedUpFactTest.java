package de.myheatplan.domain.buildingcheck;

import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.BERLIN_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.HAMBURG_SOURCE;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.age;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.groundSource;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.groundSourceWithoutValue;
import static de.myheatplan.domain.buildingcheck.BuildingCheckTestFacts.type;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** A fact of a building check result (#104): it always has a value, its relation and its source. */
class LookedUpFactTest {

    @Test
    void given_a_fact_with_a_value_when_created_then_all_values_are_kept() {
        LookedUpFact lookedUp = new LookedUpFact(groundSource(64), FactRelation.NEAREST, HAMBURG_SOURCE);

        assertThat(lookedUp.fact()).isEqualTo(groundSource(64));
        assertThat(lookedUp.relation()).isEqualTo(FactRelation.NEAREST);
        assertThat(lookedUp.source()).isEqualTo(HAMBURG_SOURCE);
    }

    static Stream<BuildingCheckFact> valuesThatLookLikeNone() {
        return Stream.of(
                groundSource(0),
                type(BuildingTypeCategory.UNKNOWN),
                age(BuildingAgeClass.MIXED),
                age(BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS));
    }

    /** Decision 3: values of the source stay values. */
    @ParameterizedTest
    @MethodSource("valuesThatLookLikeNone")
    void given_zero_percent_unknown_mixed_or_no_residential_buildings_when_created_then_it_is_valid(
            BuildingCheckFact fact) {
        assertThat(new LookedUpFact(fact, FactRelation.CONTAINS, BERLIN_SOURCE).fact())
                .isEqualTo(fact);
    }

    static Stream<BuildingCheckFact> factsWithoutValue() {
        return Stream.of(
                groundSourceWithoutValue(), new BuildingType(Optional.empty()), new BuildingAge(Optional.empty()));
    }

    @ParameterizedTest
    @MethodSource("factsWithoutValue")
    void given_a_fact_without_a_value_when_created_then_it_fails(BuildingCheckFact fact) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new LookedUpFact(fact, FactRelation.CONTAINS, HAMBURG_SOURCE));
    }

    @Test
    void given_a_null_fact_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new LookedUpFact(null, FactRelation.CONTAINS, HAMBURG_SOURCE));
    }

    @Test
    void given_a_null_relation_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new LookedUpFact(groundSource(64), null, HAMBURG_SOURCE));
    }

    @Test
    void given_a_null_source_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new LookedUpFact(groundSource(64), FactRelation.CONTAINS, null));
    }
}
