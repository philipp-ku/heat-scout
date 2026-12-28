package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The main building type of one area (#103, US-302, ADR-0015). */
class BuildingTypeTest {

    @ParameterizedTest
    @EnumSource(BuildingTypeCategory.class)
    void given_a_category_when_created_then_it_is_kept(BuildingTypeCategory category) {
        assertThat(new BuildingType(Optional.of(category)).category()).contains(category);
    }

    @Test
    void given_a_missing_value_when_created_then_it_is_empty_and_differs_from_unknown() {
        BuildingType missing = new BuildingType(Optional.empty());

        assertThat(missing.category()).isEmpty();
        assertThat(missing).isNotEqualTo(new BuildingType(Optional.of(BuildingTypeCategory.UNKNOWN)));
    }

    @Test
    void given_a_fact_with_and_without_value_when_asked_for_the_kind_then_it_is_building_type() {
        BuildingCheckFact withValue = new BuildingType(Optional.of(BuildingTypeCategory.DETACHED_HOUSE));
        BuildingCheckFact withoutValue = new BuildingType(Optional.empty());

        assertThat(withValue.kind()).isEqualTo(BuildingCheckKind.BUILDING_TYPE);
        assertThat(withoutValue.kind()).isEqualTo(BuildingCheckKind.BUILDING_TYPE);
    }

    @Test
    void given_a_null_category_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BuildingType(null));
    }

    /** #104, decision 3: "unknown" is a statement of the source, so it is a value. */
    @ParameterizedTest
    @EnumSource(BuildingTypeCategory.class)
    void given_a_category_including_unknown_when_asked_for_a_value_then_it_has_one(BuildingTypeCategory category) {
        BuildingCheckFact fact = new BuildingType(Optional.of(category));

        assertThat(fact.hasValue()).isTrue();
    }

    @Test
    void given_a_missing_category_when_asked_for_a_value_then_it_has_none() {
        BuildingCheckFact fact = new BuildingType(Optional.empty());

        assertThat(fact.hasValue()).isFalse();
    }
}
