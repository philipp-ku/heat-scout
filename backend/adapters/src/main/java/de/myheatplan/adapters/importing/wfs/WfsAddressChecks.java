package de.myheatplan.adapters.importing.wfs;

import de.myheatplan.usecases.importing.SourceAnomaly;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Checks the values of an address feature before it is mapped to an address (ADR-0003). A feature without one of
 * the required attributes or the geometry is reported with {@link SourceAnomaly#MISSING} for each missing value;
 * only if nothing is missing, a house number that is not a positive number and a postcode that does not have five
 * digits are reported with {@link SourceAnomaly#INVALID}. An anomaly names the attribute only, never the raw value,
 * because it is part of an address (NFR-001).
 */
public final class WfsAddressChecks {

    private static final Pattern HOUSE_NUMBER_PATTERN = Pattern.compile("\\d{1,9}");
    private static final Pattern POSTCODE_PATTERN = Pattern.compile("\\d{5}");

    private final List<String> requiredAttributes;
    private final String houseNumberAttribute;
    private final String postcodeAttribute;
    private final String geometryField;

    /**
     * Creates the checks.
     *
     * @param requiredAttributes attributes that must have a value; must contain the house number and postcode
     *     attributes
     * @param houseNumberAttribute attribute of the house number, e.g. {@code hausnummer}
     * @param postcodeAttribute attribute of the postcode, e.g. {@code postleitzahl}
     * @param geometryField field named in the anomaly of a missing geometry, e.g. {@code position}
     * @throws IllegalArgumentException if the house number or postcode attribute is not required
     */
    public WfsAddressChecks(
            List<String> requiredAttributes,
            String houseNumberAttribute,
            String postcodeAttribute,
            String geometryField) {
        this.requiredAttributes =
                List.copyOf(Objects.requireNonNull(requiredAttributes, "requiredAttributes must not be null"));
        this.houseNumberAttribute =
                Objects.requireNonNull(houseNumberAttribute, "houseNumberAttribute must not be null");
        this.postcodeAttribute = Objects.requireNonNull(postcodeAttribute, "postcodeAttribute must not be null");
        this.geometryField = Objects.requireNonNull(geometryField, "geometryField must not be null");
        requireRequired(houseNumberAttribute);
        requireRequired(postcodeAttribute);
    }

    /** Returns the missing values of the feature or, if none is missing, its invalid values; empty if it is valid. */
    public List<SourceAnomaly> anomaliesOf(WfsFeature feature) {
        List<SourceAnomaly> missing = missingValuesOf(feature);
        return missing.isEmpty() ? invalidValuesOf(feature) : missing;
    }

    private void requireRequired(String attribute) {
        if (!requiredAttributes.contains(attribute)) {
            throw new IllegalArgumentException(
                    "requiredAttributes " + requiredAttributes + " must contain " + attribute);
        }
    }

    private List<SourceAnomaly> missingValuesOf(WfsFeature feature) {
        List<SourceAnomaly> missing = new ArrayList<>();
        for (String attribute : requiredAttributes) {
            if (feature.value(attribute).isEmpty()) {
                missing.add(anomaly(feature, attribute, SourceAnomaly.MISSING));
            }
        }
        if (feature.geometry().isEmpty()) {
            missing.add(anomaly(feature, geometryField, SourceAnomaly.MISSING));
        }
        return missing;
    }

    private List<SourceAnomaly> invalidValuesOf(WfsFeature feature) {
        List<SourceAnomaly> invalid = new ArrayList<>();
        if (!isPositiveNumber(valueOf(feature, houseNumberAttribute))) {
            invalid.add(anomaly(feature, houseNumberAttribute, SourceAnomaly.INVALID));
        }
        if (!POSTCODE_PATTERN.matcher(valueOf(feature, postcodeAttribute)).matches()) {
            invalid.add(anomaly(feature, postcodeAttribute, SourceAnomaly.INVALID));
        }
        return invalid;
    }

    private static boolean isPositiveNumber(String value) {
        return HOUSE_NUMBER_PATTERN.matcher(value).matches() && Integer.parseInt(value) > 0;
    }

    private static String valueOf(WfsFeature feature, String attribute) {
        return feature.value(attribute).orElseThrow();
    }

    private static SourceAnomaly anomaly(WfsFeature feature, String field, String marker) {
        return new SourceAnomaly(feature.areaKey(), field, marker);
    }
}
