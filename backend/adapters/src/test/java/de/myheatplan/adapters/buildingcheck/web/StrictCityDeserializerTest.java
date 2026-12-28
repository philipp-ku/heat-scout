package de.myheatplan.adapters.buildingcheck.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import de.myheatplan.domain.shared.heatsupply.City;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.json.JsonMapper;

/** City of a request (#104): only the exact names; by default, Jackson also accepts the position of an enum value. */
class StrictCityDeserializerTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @ParameterizedTest
    @EnumSource(City.class)
    void given_the_name_of_a_city_when_reading_then_it_is_the_city(City city) {
        assertThat(read("\"" + city.name() + "\"")).isEqualTo(city);
    }

    @Test
    void given_null_when_reading_then_the_city_is_missing() {
        assertThat(read("null")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "1", "\"0\"", "\"Berlin\"", "\" BERLIN\"", "\"\"", "\"MUNICH\"", "true", "{}", "[]"})
    void given_anything_else_when_reading_then_it_is_rejected(String json) {
        assertThatExceptionOfType(JacksonException.class).isThrownBy(() -> read(json));
    }

    private static City read(String json) {
        return JSON.readValue("{\"city\": " + json + "}", Holder.class).city();
    }

    private record Holder(
            @JsonDeserialize(using = StrictCityDeserializer.class)
            City city) {}
}
