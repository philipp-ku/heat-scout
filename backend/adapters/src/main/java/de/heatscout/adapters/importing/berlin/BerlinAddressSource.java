package de.heatscout.adapters.importing.berlin;

import de.heatscout.adapters.importing.wfs.WfsFeature;
import de.heatscout.adapters.importing.wfs.WfsFeatureParser;
import de.heatscout.domain.shared.address.Address;
import de.heatscout.domain.shared.heatsupply.City;
import de.heatscout.usecases.importing.AddressSource;
import de.heatscout.usecases.importing.AreaGeometry;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import de.heatscout.usecases.importing.ImportedAddress;
import de.heatscout.usecases.importing.License;
import de.heatscout.usecases.importing.SourceAnomaly;
import de.heatscout.usecases.importing.SourceDescription;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.locationtech.jts.io.WKBWriter;

/**
 * Reads the Berlin address points (DS-BER-02) from the WFS {@code adressen_rbs} page by page, sorted by the address
 * key {@code adr_ident}, and hands each page over as one batch (ADR-0003). The WFS attributes are mapped to an
 * {@link Address} here: {@code strnam} street, {@code hausnr} house number, {@code hausnrz} suffix, {@code postleit}
 * postcode, {@code ot_name} district, {@code bez_name} borough. A feature without one of the required values or
 * the geometry is skipped and reported as {@link SourceAnomaly#MISSING}; a feature whose house number is not a
 * positive number or whose postcode does not have five digits is skipped and reported as
 * {@link SourceAnomaly#INVALID}, without the raw value (NFR-001). Every address type ({@code str_typ}) is imported.
 */
public final class BerlinAddressSource implements AddressSource {

    /** Id of the Berlin address source in docs/data-sources.md. */
    public static final String SOURCE_ID = "DS-BER-02";

    /** License and attribution of the source as documented in docs/data-sources.md (US-105). */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            new License(
                    "dl-de/zero-2-0",
                    "Datenlizenz Deutschland – Zero – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/zero-2-0")),
            Optional.empty());

    /** Namespace of the feature elements of the source. */
    public static final String SOURCE_NAMESPACE = "adressen_rbs";

    /** Source attribute that identifies an address. */
    public static final String ADDRESS_KEY = "adr_ident";

    /** Source attribute of the point geometry. */
    public static final String GEOMETRY = "geom";

    /** EPSG code of the source geometries. */
    public static final int SOURCE_SRID = 25833;

    private static final String TYPE_NAME = SOURCE_NAMESPACE + ":adressen_rbs";
    private static final String STREET = "strnam";
    private static final String HOUSE_NUMBER = "hausnr";
    private static final String HOUSE_NUMBER_SUFFIX = "hausnrz";
    private static final String POSTCODE = "postleit";
    private static final String DISTRICT = "ot_name";
    private static final String BOROUGH = "bez_name";
    private static final Pattern HOUSE_NUMBER_PATTERN = Pattern.compile("\\d{1,9}");
    private static final Pattern POSTCODE_PATTERN = Pattern.compile("\\d{5}");
    private static final List<String> REQUIRED_VALUES = List.of(STREET, HOUSE_NUMBER, POSTCODE, DISTRICT, BOROUGH);
    private static final List<String> PROPERTY_NAMES =
            List.of(ADDRESS_KEY, STREET, HOUSE_NUMBER, HOUSE_NUMBER_SUFFIX, POSTCODE, DISTRICT, BOROUGH, GEOMETRY);

    private final BerlinWfsClient client;
    private final WfsFeatureParser parser;

    /**
     * Creates the source.
     *
     * @param client client of the address WFS, sorted by {@code adr_ident}
     * @param parser parser for namespace {@code adressen_rbs}, key {@code adr_ident} and EPSG:25833
     */
    public BerlinAddressSource(BerlinWfsClient client, WfsFeatureParser parser) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
    }

    /**
     * Reads all address points and hands over the addresses of each page as one batch before the next page is
     * requested.
     *
     * @throws HeatSupplySourceException if a page cannot be read or the pages are inconsistent
     */
    @Override
    public List<SourceAnomaly> read(Consumer<List<ImportedAddress>> batchConsumer) {
        List<SourceAnomaly> anomalies = new ArrayList<>();
        client.fetchPages(TYPE_NAME, PROPERTY_NAMES, page -> batchConsumer.accept(addressesOf(page, anomalies)));
        return anomalies;
    }

    private List<ImportedAddress> addressesOf(String page, List<SourceAnomaly> anomalies) {
        List<ImportedAddress> addresses = new ArrayList<>();
        WKBWriter wkbWriter = new WKBWriter(2);
        for (WfsFeature feature : parser.parse(page)) {
            List<SourceAnomaly> problems = missingValuesOf(feature);
            if (problems.isEmpty()) {
                problems = invalidValuesOf(feature);
            }
            if (problems.isEmpty()) {
                addresses.add(toImportedAddress(feature, wkbWriter));
            } else {
                anomalies.addAll(problems);
            }
        }
        return addresses;
    }

    /** Reports only the attribute, never the raw value, because it is part of an address (NFR-001). */
    private static List<SourceAnomaly> invalidValuesOf(WfsFeature feature) {
        List<SourceAnomaly> invalid = new ArrayList<>();
        if (!isPositiveNumber(requiredValue(feature, HOUSE_NUMBER))) {
            invalid.add(new SourceAnomaly(feature.areaKey(), HOUSE_NUMBER, SourceAnomaly.INVALID));
        }
        if (!POSTCODE_PATTERN.matcher(requiredValue(feature, POSTCODE)).matches()) {
            invalid.add(new SourceAnomaly(feature.areaKey(), POSTCODE, SourceAnomaly.INVALID));
        }
        return invalid;
    }

    private static boolean isPositiveNumber(String value) {
        return HOUSE_NUMBER_PATTERN.matcher(value).matches() && Integer.parseInt(value) > 0;
    }

    private static List<SourceAnomaly> missingValuesOf(WfsFeature feature) {
        List<SourceAnomaly> missing = new ArrayList<>(REQUIRED_VALUES.stream()
                .filter(attribute -> feature.value(attribute).isEmpty())
                .map(attribute -> missingValue(feature, attribute))
                .toList());
        if (feature.geometry().isEmpty()) {
            missing.add(missingValue(feature, GEOMETRY));
        }
        return missing;
    }

    private static SourceAnomaly missingValue(WfsFeature feature, String attribute) {
        return new SourceAnomaly(feature.areaKey(), attribute, SourceAnomaly.MISSING);
    }

    private static ImportedAddress toImportedAddress(WfsFeature feature, WKBWriter wkbWriter) {
        Address address = new Address(
                City.BERLIN,
                feature.areaKey(),
                requiredValue(feature, STREET),
                Integer.parseInt(requiredValue(feature, HOUSE_NUMBER)),
                feature.value(HOUSE_NUMBER_SUFFIX),
                requiredValue(feature, POSTCODE),
                requiredValue(feature, DISTRICT),
                requiredValue(feature, BOROUGH));
        byte[] wkb = wkbWriter.write(feature.geometry().orElseThrow());
        return new ImportedAddress(address, new AreaGeometry(wkb, SOURCE_SRID));
    }

    private static String requiredValue(WfsFeature feature, String attribute) {
        return feature.value(attribute).orElseThrow();
    }
}
