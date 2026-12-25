package de.heatscout.adapters.buildingcheck.web;

import de.heatscout.domain.buildingcheck.BuildingCheckResult;
import de.heatscout.domain.buildingcheck.FactSource;
import de.heatscout.domain.buildingcheck.LookedUpFact;
import de.heatscout.domain.shared.buildingcheck.BuildingAge;
import de.heatscout.domain.shared.buildingcheck.BuildingCheckKind;
import de.heatscout.domain.shared.buildingcheck.BuildingType;
import de.heatscout.domain.shared.buildingcheck.GeothermalPermission;
import de.heatscout.domain.shared.buildingcheck.HeatPumpPotential;

/** Maps the domain result of a building check lookup to the response DTOs. */
public final class BuildingCheckResponseMapper {

    private static final HeatPumpPotentialResponse NO_POTENTIAL =
            new HeatPumpPotentialResponse(FactStatus.NO_INFORMATION, null, null, null);
    private static final BuildingTypeResponse NO_TYPE =
            new BuildingTypeResponse(FactStatus.NO_INFORMATION, null, null, null);
    private static final BuildingAgeResponse NO_AGE =
            new BuildingAgeResponse(FactStatus.NO_INFORMATION, null, null, null);
    private static final GeothermalPermissionResponse NO_PERMISSION =
            new GeothermalPermissionResponse(FactStatus.NO_INFORMATION, null, null, null);

    /** Returns the response for the given result; a fact of the city without a value has only its status. */
    public BuildingCheckLookupResponse toResponse(BuildingCheckResult result) {
        return switch (result.city()) {
            case HAMBURG ->
                new BuildingCheckLookupResponse(
                        result.city(),
                        potentialOf(result, BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE),
                        potentialOf(result, BuildingCheckKind.HEAT_PUMP_AIR_SOURCE),
                        null,
                        null,
                        null,
                        null,
                        null);
            case BERLIN ->
                new BuildingCheckLookupResponse(
                        result.city(),
                        null,
                        null,
                        buildingTypeOf(result),
                        buildingAgeOf(result),
                        geothermalPermissionOf(result),
                        null, // STUB for #141
                        heatPumpHintOf(result));
        };
    }

    private static HeatPumpPotentialResponse potentialOf(BuildingCheckResult result, BuildingCheckKind kind) {
        return result.factOf(kind)
                .map(lookedUp -> toPotential((HeatPumpPotential) lookedUp.fact(), lookedUp))
                .orElse(NO_POTENTIAL);
    }

    private static BuildingTypeResponse buildingTypeOf(BuildingCheckResult result) {
        return result.factOf(BuildingCheckKind.BUILDING_TYPE)
                .map(lookedUp -> toBuildingType((BuildingType) lookedUp.fact(), lookedUp))
                .orElse(NO_TYPE);
    }

    private static BuildingAgeResponse buildingAgeOf(BuildingCheckResult result) {
        return result.factOf(BuildingCheckKind.BUILDING_AGE)
                .map(lookedUp -> toBuildingAge((BuildingAge) lookedUp.fact(), lookedUp))
                .orElse(NO_AGE);
    }

    private static GeothermalPermissionResponse geothermalPermissionOf(BuildingCheckResult result) {
        return result.factOf(BuildingCheckKind.GEOTHERMAL_PERMISSION)
                .map(lookedUp -> toGeothermalPermission((GeothermalPermission) lookedUp.fact(), lookedUp))
                .orElse(NO_PERMISSION);
    }

    private static HeatPumpHintResponse heatPumpHintOf(BuildingCheckResult result) {
        return result.heatPumpHint()
                .map(reason -> new HeatPumpHintResponse(reason.level().orElse(null), reason))
                .orElse(null);
    }

    private static HeatPumpPotentialResponse toPotential(HeatPumpPotential potential, LookedUpFact lookedUp) {
        return new HeatPumpPotentialResponse(
                FactStatus.AVAILABLE,
                potential.buildingSharePercent().orElseThrow(),
                lookedUp.relation(),
                toSource(lookedUp.source()));
    }

    private static BuildingTypeResponse toBuildingType(BuildingType type, LookedUpFact lookedUp) {
        return new BuildingTypeResponse(
                FactStatus.AVAILABLE, type.category().orElseThrow(), lookedUp.relation(), toSource(lookedUp.source()));
    }

    private static BuildingAgeResponse toBuildingAge(BuildingAge age, LookedUpFact lookedUp) {
        return new BuildingAgeResponse(
                FactStatus.AVAILABLE, age.ageClass().orElseThrow(), lookedUp.relation(), toSource(lookedUp.source()));
    }

    private static GeothermalPermissionResponse toGeothermalPermission(
            GeothermalPermission permission, LookedUpFact lookedUp) {
        return new GeothermalPermissionResponse(
                FactStatus.AVAILABLE,
                permission.type().orElseThrow(),
                lookedUp.relation(),
                toSource(lookedUp.source()));
    }

    private static FactSourceResponse toSource(FactSource source) {
        return new FactSourceResponse(
                source.sourceId(),
                source.attributionText().orElse(null),
                source.license().name(),
                source.license().url().toString(),
                source.dataDate().date(),
                source.dataDate().kind());
    }
}
