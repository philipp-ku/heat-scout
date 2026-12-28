package de.myheatplan.adapters.search.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import de.myheatplan.domain.shared.heatsupply.City;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * An address found by the search or nearest to a point. It usually equals the typed text or shows the clicked place,
 * so {@link #toString()} shows neither the address nor its location; Spring logs response bodies at DEBUG through it (NFR-001, NFR-002).
 *
 * @param formatted the address as one line, e.g. {@code Rathausmarkt 1, 20095 Hamburg}
 * @param street street name
 * @param houseNumber house number
 * @param houseNumberSuffix house number suffix in upper case, or {@code null}
 * @param postcode five-digit postcode
 * @param district district (Ortsteil)
 * @param city city of the address
 * @param location location of the address as a GeoJSON point, accepted unchanged by the heat supply area lookup
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Address of the address index of Berlin or Hamburg.")
public record FoundAddressResponse(
        @Schema(
                description = "The address as one line: street, house number with suffix, postcode and city.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String formatted,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String street,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int houseNumber,

        @Schema(description = "House number suffix in upper case, e.g. A; omitted if absent.")
        String houseNumberSuffix,

        @Schema(description = "Five-digit postcode.", requiredMode = Schema.RequiredMode.REQUIRED)
        String postcode,

        @Schema(description = "District (Ortsteil).", requiredMode = Schema.RequiredMode.REQUIRED)
        String district,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) City city,

        @Schema(
                description = "Location of the address as a GeoJSON Point in EPSG:4326; can be passed unchanged"
                        + " to the heat supply area lookup.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        GeoJsonGeometry location) {

    @Override
    public String toString() {
        return "FoundAddressResponse[city=" + city + ", address=<redacted>, location=<redacted>]";
    }
}
