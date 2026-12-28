package de.myheatplan.domain.shared.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Whether geothermal use is permitted in one area (#113, US-305, ADR-0015). */
class GeothermalPermissionTest {

    /** Water is a statement of the source, so it is a value. */
    @ParameterizedTest
    @EnumSource(GeothermalPermissionType.class)
    void given_a_type_including_water_when_created_then_it_is_kept_and_has_a_value(GeothermalPermissionType type) {
        GeothermalPermission permission = new GeothermalPermission(Optional.of(type));

        assertThat(permission.type()).contains(type);
        assertThat(permission.hasValue()).isTrue();
    }

    @Test
    void given_a_missing_type_when_created_then_it_has_no_value_and_differs_from_water() {
        GeothermalPermission missing = new GeothermalPermission(Optional.empty());

        assertThat(missing.type()).isEmpty();
        assertThat(missing.hasValue()).isFalse();
        assertThat(missing).isNotEqualTo(new GeothermalPermission(Optional.of(GeothermalPermissionType.WATER)));
    }

    @Test
    void given_a_fact_with_and_without_value_when_asked_for_the_kind_then_it_is_geothermal_permission() {
        BuildingCheckFact withValue = new GeothermalPermission(Optional.of(GeothermalPermissionType.NOT_PERMITTED));
        BuildingCheckFact withoutValue = new GeothermalPermission(Optional.empty());

        assertThat(withValue.kind()).isEqualTo(BuildingCheckKind.GEOTHERMAL_PERMISSION);
        assertThat(withoutValue.kind()).isEqualTo(BuildingCheckKind.GEOTHERMAL_PERMISSION);
    }

    @Test
    void given_a_null_type_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new GeothermalPermission(null));
    }
}
