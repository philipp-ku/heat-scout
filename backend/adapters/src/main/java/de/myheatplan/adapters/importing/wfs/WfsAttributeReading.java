package de.myheatplan.adapters.importing.wfs;

import de.myheatplan.usecases.importing.SourceAnomaly;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.DoublePredicate;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Value read from one source attribute of a feature. A value that is missing or unusable is reported and never
 * guessed, so there is either a value or an anomaly.
 *
 * @param value the usable value
 * @param anomaly the source value if it is unusable, or {@link SourceAnomaly#MISSING}
 */
public record WfsAttributeReading<T>(Optional<T> value, Optional<SourceAnomaly> anomaly) {

    /** Plain decimals without a sign; the limits of the digits keep the values finite. */
    private static final Pattern DECIMAL = Pattern.compile("\\d{1,15}(\\.\\d{1,15})?");

    private static final String HTTPS = "https";

    public WfsAttributeReading {
        Objects.requireNonNull(value, "value must not be null");
        Objects.requireNonNull(anomaly, "anomaly must not be null");
        if (value.isPresent() == anomaly.isPresent()) {
            throw new IllegalArgumentException("there must be either a value or an anomaly");
        }
    }

    /**
     * Reads the given attribute.
     *
     * @param parser parses the source value; empty if it is unusable
     */
    public static <T> WfsAttributeReading<T> of(
            WfsFeature feature, String attribute, Function<String, Optional<T>> parser) {
        Optional<String> sourceValue = feature.value(attribute);
        Optional<T> value = sourceValue.flatMap(parser);
        Optional<SourceAnomaly> anomaly = value.isPresent()
                ? Optional.empty()
                : Optional.of(
                        new SourceAnomaly(feature.areaKey(), attribute, sourceValue.orElse(SourceAnomaly.MISSING)));
        return new WfsAttributeReading<>(value, anomaly);
    }

    /** Reads the given attribute as plain decimal without a sign. */
    public static WfsAttributeReading<Double> ofDecimal(WfsFeature feature, String attribute) {
        return ofDecimal(feature, attribute, decimal -> true);
    }

    /** Reads the given attribute as plain decimal without a sign that is only usable if it is accepted. */
    public static WfsAttributeReading<Double> ofDecimal(
            WfsFeature feature, String attribute, DoublePredicate accepted) {
        return of(feature, attribute, value -> parseDecimal(value).filter(accepted::test));
    }

    /**
     * Reads the given attribute as https link to exactly the given host, without user info and port. Spaces, which some
     * sources deliver although a URI does not allow them, are encoded.
     */
    public static WfsAttributeReading<URI> ofHttpsLink(WfsFeature feature, String attribute, String host) {
        return of(feature, attribute, value -> parseUri(value).filter(uri -> isHttpsLinkTo(uri, host)));
    }

    private static Optional<Double> parseDecimal(String value) {
        return DECIMAL.matcher(value).matches() ? Optional.of(Double.valueOf(value)) : Optional.empty();
    }

    private static Optional<URI> parseUri(String value) {
        try {
            return Optional.of(new URI(value.replace(" ", "%20")));
        } catch (URISyntaxException e) {
            return Optional.empty();
        }
    }

    /** The authority equals the host only without user info and port. */
    private static boolean isHttpsLinkTo(URI uri, String host) {
        return HTTPS.equals(uri.getScheme()) && host.equals(uri.getRawAuthority());
    }
}
