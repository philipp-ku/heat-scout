package de.myheatplan.adapters.search.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyQualifier;
import de.myheatplan.domain.shared.heatsupply.NetworkKind;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One outlook statement of an area (ADR-0004); absent optional values are omitted.
 *
 * @param kind kind of the statement
 * @param referenceYear year the statement refers to
 * @param category heat supply category
 * @param qualifier qualifier of a possible heat network, or {@code null}
 * @param expectedPeriod expected connection period of a planned heat network, or {@code null}
 * @param networkKind kind of the heat network, or {@code null}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Outlook statement of a heat plan about an area in a reference year.")
public record SupplyStatementResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) StatementKind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int referenceYear,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) HeatSupplyCategory category,

        @Schema(description = "Only with category HEAT_NETWORK_POSSIBLE; omitted if absent.")
        HeatSupplyQualifier qualifier,

        @Schema(description = "Only with category HEAT_NETWORK_PLANNED; omitted if absent.")
        ExpectedPeriodResponse expectedPeriod,

        @Schema(description = "Omitted if absent.") NetworkKind networkKind) {}
