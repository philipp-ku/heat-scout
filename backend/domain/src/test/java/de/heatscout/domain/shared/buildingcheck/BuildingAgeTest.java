package de.heatscout.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The predominant building age of one area (#103, US-302, ADR-0015). */
class BuildingAgeTest {

    @ParameterizedTest
    @EnumSource(BuildingAgeClass.class)
    void given_an_age_class_when_created_then_it_is_kept(BuildingAgeClass ageClass) {
        assertThat(new BuildingAge(Optional.of(ageClass)).ageClass()).contains(ageClass);
    }

    @Test
    void given_a_missing_value_when_created_then_it_is_empty_and_differs_from_mixed_and_no_residential_buildings() {
        BuildingAge missing = new BuildingAge(Optional.empty());

        assertThat(missing.ageClass()).isEmpty();
        assertThat(missing)
                .isNotEqualTo(new BuildingAge(Optional.of(BuildingAgeClass.MIXED)))
                .isNotEqualTo(new BuildingAge(Optional.of(BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS)));
    }

    @Test
    void given_a_fact_with_and_without_value_when_asked_for_the_kind_then_it_is_building_age() {
        BuildingCheckFact withValue = new BuildingAge(Optional.of(BuildingAgeClass.BEFORE_1919));
        BuildingCheckFact withoutValue = new BuildingAge(Optional.empty());

        assertThat(withValue.kind()).isEqualTo(BuildingCheckKind.BUILDING_AGE);
        assertThat(withoutValue.kind()).isEqualTo(BuildingCheckKind.BUILDING_AGE);
    }

    @Test
    void given_a_null_age_class_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BuildingAge(null));
    }
}
