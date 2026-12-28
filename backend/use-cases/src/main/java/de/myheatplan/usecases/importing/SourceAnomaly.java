package de.myheatplan.usecases.importing;

import java.util.Objects;

/**
 * Something in the source that was imported with a fallback and must be reported, e.g. an unknown
 * value of a source attribute, an area key that is missing in one of the source layers or an invalid
 * geometry.
 *
 * @param areaKey key of the affected area in the source
 * @param field source attribute or layer the anomaly refers to
 * @param value raw value found in the source, or a marker such as {@code missing}
 */
public record SourceAnomaly(String areaKey, String field, String value) {

    /** Marker value for an area key that is missing in a source layer. */
    public static final String MISSING = "missing";

    /** Marker value for a source value that is present but invalid, used where the raw value must not be reported. */
    public static final String INVALID = "invalid";

    /** Field of an anomaly that reports an invalid source geometry; its value is the validation message. */
    public static final String GEOMETRY_FIELD = "geometry";

    public SourceAnomaly {
        requireNotBlank(areaKey, "areaKey");
        requireNotBlank(field, "field");
        requireNotBlank(value, "value");
    }

    private static void requireNotBlank(String text, String name) {
        Objects.requireNonNull(text, name + " must not be null");
        if (text.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank but was '" + text + "'");
        }
    }
}
