package de.myheatplan.app.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.junit.jupiter.api.Test;

/**
 * Unit test of the names of the known sources (#57 criterion 3, #70 criterion 4, #102 criterion 6, #103 criterion 6, #113 criterion 5, #146, #144 criterion 5, #110 criterion 5, #159); that they match the imports wired in the
 * context is checked in {@link ImportApplicationTest}.
 */
class ImportSourceNamesTest {

    @Test
    void given_the_known_sources_then_they_are_the_ten_agreed_names_in_this_order() {
        assertThat(ImportSourceNames.ALL)
                .containsExactly(
                        "berlin",
                        "berlin-addresses",
                        "berlin-buildings",
                        "berlin-geothermal-permission",
                        "berlin-ground-source-yield",
                        "berlin-solar-potential",
                        "hamburg",
                        "hamburg-addresses",
                        "hamburg-heat-pump-potential",
                        "hamburg-heating-mix",
                        "hamburg-solar-potential");
    }

    @Test
    void given_the_known_sources_then_they_are_sorted_ascending() {
        assertThat(ImportSourceNames.ALL).isSorted();
    }

    @Test
    void given_the_berlin_building_source_then_its_name_is_berlin_buildings() {
        assertThat(ImportSourceNames.BERLIN_BUILDINGS).isEqualTo("berlin-buildings");
    }

    @Test
    void given_the_berlin_geothermal_permission_source_then_its_name_is_berlin_geothermal_permission() {
        assertThat(ImportSourceNames.BERLIN_GEOTHERMAL_PERMISSION).isEqualTo("berlin-geothermal-permission");
    }

    @Test
    void given_the_berlin_solar_potential_source_then_its_name_is_berlin_solar_potential() {
        assertThat(ImportSourceNames.BERLIN_SOLAR_POTENTIAL).isEqualTo("berlin-solar-potential");
    }

    @Test
    void given_the_berlin_ground_source_yield_source_then_its_name_is_berlin_ground_source_yield() {
        assertThat(ImportSourceNames.BERLIN_GROUND_SOURCE_YIELD).isEqualTo("berlin-ground-source-yield");
    }

    @Test
    void given_the_hamburg_address_source_then_its_name_is_hamburg_addresses() {
        assertThat(ImportSourceNames.HAMBURG_ADDRESSES).isEqualTo("hamburg-addresses");
    }

    @Test
    void given_the_hamburg_heat_pump_potential_source_then_its_name_is_hamburg_heat_pump_potential() {
        assertThat(ImportSourceNames.HAMBURG_HEAT_PUMP_POTENTIAL).isEqualTo("hamburg-heat-pump-potential");
    }

    @Test
    void given_the_hamburg_heating_mix_source_then_its_name_is_hamburg_heating_mix() {
        assertThat(ImportSourceNames.HAMBURG_HEATING_MIX).isEqualTo("hamburg-heating-mix");
    }

    @Test
    void given_the_hamburg_solar_potential_source_then_its_name_is_hamburg_solar_potential() {
        assertThat(ImportSourceNames.HAMBURG_SOLAR_POTENTIAL).isEqualTo("hamburg-solar-potential");
    }

    @Test
    void given_the_known_sources_when_modifying_them_then_it_fails() {
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> ImportSourceNames.ALL.add("bremen"));
    }
}
