package de.myheatplan.domain.buildingcheck;

import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.buildingcheck.BuildingAge;
import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermission;
import de.myheatplan.domain.shared.buildingcheck.GeothermalPermissionType;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYield;
import de.myheatplan.domain.shared.buildingcheck.GroundSourceYieldClass;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpType;
import de.myheatplan.domain.shared.buildingcheck.HeatingMix;
import de.myheatplan.domain.shared.buildingcheck.HeatingShares;
import de.myheatplan.domain.shared.buildingcheck.SolarCapacity;
import de.myheatplan.domain.shared.buildingcheck.SolarNote;
import de.myheatplan.domain.shared.buildingcheck.SolarPotential;
import java.net.URI;
import java.time.LocalDate;
import java.util.Optional;
import java.util.OptionalInt;

/** Test support: facts, sources and candidates in the shape the lookup reads them. Not production code. */
final class BuildingCheckTestFacts {

    static final License LICENSE = new License(
            "dl-de/by-2-0",
            "Datenlizenz Deutschland – Namensnennung – Version 2.0",
            URI.create("https://www.govdata.de/dl-de/by-2-0"));
    static final DataDate DATA_DATE = new DataDate(LocalDate.of(2026, 12, 24), DataDateKind.IMPORT_DATE);
    static final FactSource HAMBURG_SOURCE = source("DS-HH-03");
    static final FactSource HAMBURG_HEATING_MIX_SOURCE = source("DS-HH-01");
    static final FactSource BERLIN_SOURCE = source("DS-BER-01");
    static final FactSource BERLIN_GEOTHERMAL_SOURCE = source("DS-BER-03");
    static final FactSource BERLIN_SOLAR_SOURCE = source("DS-BER-04");
    static final FactSource HAMBURG_SOLAR_SOURCE = source("DS-HH-06");
    static final FactSource BERLIN_YIELD_SOURCE = source("DS-BER-05");

    private BuildingCheckTestFacts() {}

    static FactSource source(String sourceId) {
        return new FactSource(sourceId, LICENSE, Optional.of("Attribution of " + sourceId), DATA_DATE);
    }

    static BuildingCheckFact groundSource(int sharePercent) {
        return new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(sharePercent));
    }

    static BuildingCheckFact groundSourceWithoutValue() {
        return new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, OptionalInt.empty());
    }

    static BuildingCheckFact airSource(int sharePercent) {
        return new HeatPumpPotential(HeatPumpType.AIR_SOURCE, OptionalInt.of(sharePercent));
    }

    static BuildingCheckFact type(BuildingTypeCategory category) {
        return new BuildingType(Optional.of(category));
    }

    static BuildingCheckFact age(BuildingAgeClass ageClass) {
        return new BuildingAge(Optional.of(ageClass));
    }

    static BuildingCheckFact permission(GeothermalPermissionType type) {
        return new GeothermalPermission(Optional.of(type));
    }

    /** Solar potential of a building whose roof has space for the given number of modules, 0.4 kWp each. */
    static BuildingCheckFact solar(int moduleCount) {
        SolarCapacity capacity = new SolarCapacity(0.4 * moduleCount, Optional.of(2.5 * moduleCount));
        return new SolarPotential(Optional.of(capacity), Optional.of(false), Optional.empty(), Optional.empty());
    }

    static BuildingCheckFact solarWithoutValue() {
        return new SolarPotential(Optional.empty(), Optional.of(false), Optional.empty(), Optional.empty());
    }

    /** Solar potential in Hamburg whose area contradicts the power: no area, no monument value, but a note. */
    static BuildingCheckFact solarWithNote(double peakPowerKilowatts) {
        SolarCapacity capacity = new SolarCapacity(peakPowerKilowatts, Optional.empty());
        return new SolarPotential(
                Optional.of(capacity),
                Optional.empty(),
                Optional.empty(),
                Optional.of(SolarNote.AREA_CONTRADICTS_POWER));
    }

    static BuildingCheckFact groundYield(GroundSourceYieldClass yieldClass) {
        return new GroundSourceYield(Optional.of(yieldClass), 100, 2400);
    }

    static BuildingCheckFact groundYieldWithoutValue() {
        return new GroundSourceYield(Optional.empty(), 100, 2400);
    }

    /** Heating mix of an area with five different shares. */
    static BuildingCheckFact heatingMix() {
        return new HeatingMix(Optional.of(new HeatingShares(35, 21, 4, 30, 10)));
    }

    static FactCandidate contained(BuildingCheckFact fact, String areaKey, FactSource source) {
        return new FactCandidate(fact, areaKey, true, 0.0, source);
    }

    static FactCandidate outside(BuildingCheckFact fact, String areaKey, double distanceMetres, FactSource source) {
        return new FactCandidate(fact, areaKey, false, distanceMetres, source);
    }
}
