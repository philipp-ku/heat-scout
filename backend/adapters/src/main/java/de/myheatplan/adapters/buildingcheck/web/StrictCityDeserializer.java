package de.myheatplan.adapters.buildingcheck.web;

import de.myheatplan.domain.shared.heatsupply.City;
import java.util.Arrays;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.exc.MismatchedInputException;

/**
 * Reads a city only from its exact name, as documented in the API contract. By default, Jackson also accepts the
 * position of an enum value. Error messages never contain the value.
 */
public final class StrictCityDeserializer extends ValueDeserializer<City> {

    @Override
    public City deserialize(JsonParser parser, DeserializationContext context) {
        if (!parser.hasToken(JsonToken.VALUE_STRING)) {
            throw notACity(parser);
        }
        String name = parser.getString();
        return Arrays.stream(City.values())
                .filter(city -> city.name().equals(name))
                .findFirst()
                .orElseThrow(() -> notACity(parser));
    }

    private static MismatchedInputException notACity(JsonParser parser) {
        return MismatchedInputException.from(parser, City.class, "city must be the exact name of a covered city");
    }
}
