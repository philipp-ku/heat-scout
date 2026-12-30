package de.myheatplan.adapters.buildingcheck.web;

import de.myheatplan.domain.buildingcheck.BuildingCheckResult;
import de.myheatplan.domain.buildingcheck.FactSource;
import de.myheatplan.domain.buildingcheck.LookedUpFact;
import de.myheatplan.domain.buildingcheck.RoofSideGroup;
import de.myheatplan.domain.buildingcheck.RoofSideGroups;
import de.myheatplan.domain.buildingcheck.YearlySolarYield;
import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermission;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYield;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatingMix;
import de.myheatplan.domain.shared.buildingcheck.HeatingShares;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import de.myheatplan.domain.shared.heatsupply.City;
import java.net.URI;
import java.util.List;
import java.util.Optional;

/** Maps the domain result of a building check lookup to the response DTOs. */
public final class BuildingCheckResponseMapper {

    private static final HeatPumpPotentialResponse NO_POTENTIAL =
            new HeatPumpPotentialResponse(FactStatus.NO_INFORMATION, null, null, null);
    private static final HeatingMixResponse NO_HEATING_MIX =
            new HeatingMixResponse(FactStatus.NO_INFORMATION, null, null, null, null, null, null, null);
    private static final BuildingTypeResponse NO_TYPE =
            new BuildingTypeResponse(FactStatus.NO_INFORMATION, null, null, null);
    private static final BuildingAgeResponse NO_AGE =
            new BuildingAgeResponse(FactStatus.NO_INFORMATION, null, null, null);
    private static final GeothermalPermissionResponse NO_PERMISSION =
            new GeothermalPermissionResponse(FactStatus.NO_INFORMATION, null, null, null);
    private static final GroundSourceYieldResponse NO_YIELD =
            new GroundSourceYieldResponse(FactStatus.NO_INFORMATION, null, null, null, null, null);
    private static final SolarPotentialResponse NO_SOLAR_POTENTIAL =
            new SolarPotentialResponse(FactStatus.NO_INFORMATION, null, null, null, null, null, null, null, null, null);

    /** Returns the response for the given result; a fact of the city without a value has only its status. */
    public BuildingCheckLookupResponse toResponse(BuildingCheckResult result) {
        return switch (result.city()) {
            case HAMBURG ->
                new BuildingCheckLookupResponse(
                        result.city(),
                        potentialOf(result, BuildingCheckKind.HEAT_PUMP_GROUND_SOURCE),
                        potentialOf(result, BuildingCheckKind.HEAT_PUMP_AIR_SOURCE),
                        heatingMixOf(result),
                        null,
                        null,
                        null,
                        null,
                        solarPotentialOf(result),
                        null);
            case BERLIN ->
                new BuildingCheckLookupResponse(
                        result.city(),
                        null,
                        null,
                        null,
                        buildingTypeOf(result),
                        buildingAgeOf(result),
                        geothermalPermissionOf(result),
                        groundSourceYieldOf(result),
                        solarPotentialOf(result),
                        heatPumpHintOf(result));
        };
    }

    private static HeatPumpPotentialResponse potentialOf(BuildingCheckResult result, BuildingCheckKind kind) {
        return result.factOf(kind)
                .map(lookedUp -> toPotential((HeatPumpPotential) lookedUp.fact(), lookedUp))
                .orElse(NO_POTENTIAL);
    }

    private static HeatingMixResponse heatingMixOf(BuildingCheckResult result) {
        return result.factOf(BuildingCheckKind.HEATING_MIX)
                .map(lookedUp -> toHeatingMix((HeatingMix) lookedUp.fact(), lookedUp))
                .orElse(NO_HEATING_MIX);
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

    private static GroundSourceYieldResponse groundSourceYieldOf(BuildingCheckResult result) {
        return result.factOf(BuildingCheckKind.GROUND_SOURCE_YIELD)
                .map(lookedUp -> toGroundSourceYield((GroundSourceYield) lookedUp.fact(), lookedUp))
                .orElse(NO_YIELD);
    }

    private static SolarPotentialResponse solarPotentialOf(BuildingCheckResult result) {
        return result.factOf(BuildingCheckKind.SOLAR_POTENTIAL)
                .map(lookedUp -> toSolarPotential((SolarPotential) lookedUp.fact(), lookedUp, result.city()))
                .orElse(NO_SOLAR_POTENTIAL);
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

    private static HeatingMixResponse toHeatingMix(HeatingMix heatingMix, LookedUpFact lookedUp) {
        HeatingShares shares = heatingMix.shares().orElseThrow();
        return new HeatingMixResponse(
                FactStatus.AVAILABLE,
                shares.heatNetworkPercent(),
                shares.electricPercent(),
                shares.biogenicPercent(),
                shares.fossilPercent(),
                shares.unknownPercent(),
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

    private static GroundSourceYieldResponse toGroundSourceYield(GroundSourceYield groundYield, LookedUpFact lookedUp) {
        return new GroundSourceYieldResponse(
                FactStatus.AVAILABLE,
                groundYield.yieldClass().orElseThrow(),
                groundYield.boreholeDepthMetres(),
                groundYield.operatingHoursPerYear(),
                lookedUp.relation(),
                toSource(lookedUp.source()));
    }

    /** Without a suitable roof area there are no numbers, because a small area or 0 kWp would be misread, and no note. */
    private static SolarPotentialResponse toSolarPotential(SolarPotential potential, LookedUpFact lookedUp, City city) {
        Optional<SolarCapacity> suitableRoof = potential.capacity().filter(SolarCapacity::hasSuitableRoofArea);
        return new SolarPotentialResponse(
                FactStatus.AVAILABLE,
                suitableRoof.isPresent(),
                suitableRoof.map(SolarCapacity::peakPowerKilowatts).orElse(null),
                suitableRoof.flatMap(SolarCapacity::suitableAreaSquareMetres).orElse(null),
                potential.monument().orElse(null),
                potential.calculatorUrl().map(URI::toString).orElse(null),
                suitableRoof.flatMap(capacity -> potential.note()).orElse(null),
                suitableRoof
                        .flatMap(capacity -> YearlySolarYield.of(capacity.peakPowerKilowatts(), potential.roofSides()))
                        .map(BuildingCheckResponseMapper::toYearlyYield)
                        .orElse(null),
                toRoofSides(RoofSideGroups.of(potential.roofSides(), city)),
                toSource(lookedUp.source()));
    }

    private static YearlySolarYieldResponse toYearlyYield(YearlySolarYield yearlyYield) {
        return new YearlySolarYieldResponse(yearlyYield.fromKilowattHours(), yearlyYield.toKilowattHours());
    }

    /** Without groups, the field is omitted: an empty list could be read as a roof without sides. */
    private static List<RoofSideGroupResponse> toRoofSides(List<RoofSideGroup> groups) {
        return groups.isEmpty()
                ? null
                : groups.stream().map(BuildingCheckResponseMapper::toRoofSide).toList();
    }

    private static RoofSideGroupResponse toRoofSide(RoofSideGroup group) {
        return new RoofSideGroupResponse(
                group.direction().orElse(null),
                group.slopeFromDegrees(),
                group.slopeToDegrees(),
                group.powerSharePercent(),
                group.rating().orElse(null));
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
