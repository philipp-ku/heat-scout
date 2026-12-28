package de.myheatplan.adapters.buildingcheck.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.domain.shared.DataDateKind;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

/**
 * Source of a value, from the data version it was read from (US-301, NFR-011).
 *
 * @param sourceId id of the data source (docs/data-sources.md)
 * @param attributionText attribution text to show with the value, or {@code null}
 * @param licenseName full name of the license
 * @param licenseUrl URL of the license text
 * @param dataDate data date of the version
 * @param dataDateKind what the data date stands for
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Source of a value with its license and data date.")
public record FactSourceResponse(
        @Schema(description = "Id of the data source.", requiredMode = Schema.RequiredMode.REQUIRED)
        String sourceId,

        @Schema(description = "Attribution text to show with the value; omitted if the license requires none.")
        String attributionText,

        @Schema(description = "Full name of the license.", requiredMode = Schema.RequiredMode.REQUIRED)
        String licenseName,

        @Schema(description = "URL of the license text.", requiredMode = Schema.RequiredMode.REQUIRED)
        String licenseUrl,

        @Schema(description = "Data date; see dataDateKind.", requiredMode = Schema.RequiredMode.REQUIRED)
        LocalDate dataDate,

        @Schema(
                description = "IMPORT_DATE: the data was imported on the data date. REVISION_DATE: the source states"
                        + " the data date as its revision date.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        DataDateKind dataDateKind) {}
