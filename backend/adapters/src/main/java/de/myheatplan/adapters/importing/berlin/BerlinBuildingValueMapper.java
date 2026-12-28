package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.domain.shared.buildingcheck.BuildingAgeClass;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import java.util.Map;
import java.util.Optional;

/**
 * Maps the German values of the Berlin building layers ({@code ueberwiegendes_bj}, {@code hauptgebaeudetyp}) to the
 * domain model (R-011). Values are compared exactly.
 */
public final class BerlinBuildingValueMapper {

    private static final Map<String, BuildingAgeClass> AGE_CLASSES = Map.ofEntries(
            Map.entry("vor1919", BuildingAgeClass.BEFORE_1919),
            Map.entry("1919-1948", BuildingAgeClass.FROM_1919_TO_1948),
            Map.entry("1949-1978", BuildingAgeClass.FROM_1949_TO_1978),
            Map.entry("1979-1990", BuildingAgeClass.FROM_1979_TO_1990),
            Map.entry("1991-2000", BuildingAgeClass.FROM_1991_TO_2000),
            Map.entry("2001-2010", BuildingAgeClass.FROM_2001_TO_2010),
            Map.entry("2011-2019", BuildingAgeClass.FROM_2011_TO_2019),
            Map.entry("2020 und später", BuildingAgeClass.SINCE_2020),
            Map.entry("Gemischte Wohnbebauung diverser Baujahre", BuildingAgeClass.MIXED),
            Map.entry("keine Wohngebäude", BuildingAgeClass.NO_RESIDENTIAL_BUILDINGS));

    private static final Map<String, BuildingTypeCategory> TYPE_CATEGORIES = Map.ofEntries(
            Map.entry("EFH", BuildingTypeCategory.DETACHED_HOUSE),
            Map.entry("RH", BuildingTypeCategory.TERRACED_HOUSE),
            Map.entry("MFH", BuildingTypeCategory.APARTMENT_BUILDING),
            Map.entry("GMH", BuildingTypeCategory.LARGE_APARTMENT_BUILDING),
            Map.entry("NWG", BuildingTypeCategory.NON_RESIDENTIAL_BUILDING),
            Map.entry("Unbekannt", BuildingTypeCategory.UNKNOWN));

    /** Returns the age class of a {@code ueberwiegendes_bj} value; empty if the value is not listed. */
    public Optional<BuildingAgeClass> toAgeClass(String sourceValue) {
        return Optional.ofNullable(AGE_CLASSES.get(sourceValue));
    }

    /** Returns the building type of a {@code hauptgebaeudetyp} value; empty if the value is not listed. */
    public Optional<BuildingTypeCategory> toTypeCategory(String sourceValue) {
        return Optional.ofNullable(TYPE_CATEGORIES.get(sourceValue));
    }
}
