package de.myheatplan.adapters.importing.berlin;

import de.myheatplan.domain.shared.buildingcheck.GeothermalPermissionType;
import java.util.Map;
import java.util.Optional;

/**
 * Maps the German values of the Berlin geothermal permission layer ({@code typ}) to the domain model (R-011). The
 * complete text is compared exactly.
 */
public final class BerlinGeothermalPermissionValueMapper {

    private static final Map<String, GeothermalPermissionType> PERMISSION_TYPES = Map.of(
            "kein weiteres Handlungserfordernis",
            GeothermalPermissionType.NO_FURTHER_MEASURES,
            "geologische Begleitung mindestens der ersten Bohrung des Vorhabens erforderlich",
            GeothermalPermissionType.FIRST_BOREHOLE_SUPERVISED,
            "geologische Begleitung sowie automatisierte Überwachung und Dokumentation der Abdichtung aller Bohrungen"
                    + " erforderlich",
            GeothermalPermissionType.ALL_BOREHOLES_SUPERVISED_AND_MONITORED,
            "Erdwärmenutzung nicht zulässig (Wasserschutzgebiete)",
            GeothermalPermissionType.NOT_PERMITTED,
            "Gewässer",
            GeothermalPermissionType.WATER);

    /** Returns the permission type of a {@code typ} value; empty if the value is not listed. */
    public Optional<GeothermalPermissionType> toPermissionType(String sourceValue) {
        return Optional.ofNullable(PERMISSION_TYPES.get(sourceValue));
    }
}
