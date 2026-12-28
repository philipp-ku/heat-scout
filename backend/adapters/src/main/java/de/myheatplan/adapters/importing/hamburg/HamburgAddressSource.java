package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.wfs.WfsAddressChecks;
import de.myheatplan.adapters.importing.wfs.WfsFeature;
import de.myheatplan.adapters.importing.wfs.WfsFeatureParser;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.importing.AddressSource;
import de.myheatplan.usecases.importing.AreaGeometry;
import de.myheatplan.usecases.importing.DataSet;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import de.myheatplan.usecases.importing.ImportedAddress;
import de.myheatplan.usecases.importing.SourceAnomaly;
import de.myheatplan.usecases.importing.SourceDescription;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.namespace.QName;
import org.locationtech.jts.io.WKBWriter;

/**
 * Reads the Hamburg house coordinates (DS-HH-05) from the layer {@code dog:Hauskoordinaten} of {@code HH_WFS_DOG}
 * with one GetFeature request and hands the addresses over in batches (ADR-0003). The address comes from the
 * structured fields, not from {@code iso19112:geographicIdentifier}: {@code strassenname} street, {@code
 * hausnummer} house number, {@code hausnummernzusatz} suffix, {@code postleitzahl} postcode, the name part of
 * {@code ortsteilname} ({@code <name>,OT dddd}) district, and the name of the borough code {@code
 * regierungsbezirk} as loaded from {@code dog:Regierungsbezirke} at the start of each run. A feature with a missing
 * value is skipped and reported as {@link SourceAnomaly#MISSING}, one with an invalid value as {@link
 * SourceAnomaly#INVALID}, without the raw value (NFR-001).
 */
public final class HamburgAddressSource implements AddressSource {

    /** Id of the Hamburg address source in docs/data-sources.md. */
    public static final String SOURCE_ID = "DS-HH-05";

    /** Data set, license and attribution of the source as documented in docs/data-sources.md (US-105). */
    public static final SourceDescription DESCRIPTION = new SourceDescription(
            SOURCE_ID,
            DataSet.ADDRESSES,
            new License(
                    "dl-de/by-2-0",
                    "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/by-2-0")),
            Optional.of("Freie und Hansestadt Hamburg, Landesbetrieb Geoinformation und Vermessung"));

    /** Namespace of the address attributes of the source. */
    public static final String SOURCE_NAMESPACE = "http://www.adv-online.de/namespaces/adv/dog";

    /** Element of the point geometry, in the ISO 19112 namespace. */
    public static final QName GEOMETRY = new QName("http://www.opengis.net/iso19112", "position");

    /** Source attribute that identifies an address. */
    public static final String ADDRESS_KEY = "hausschluessel";

    /** EPSG code of the source geometries. */
    public static final int SOURCE_SRID = 25832;

    /** Layer of the house coordinates. */
    public static final String TYPE_NAME = "dog:Hauskoordinaten";

    private static final String STREET = "strassenname";
    private static final String HOUSE_NUMBER = "hausnummer";
    private static final String HOUSE_NUMBER_SUFFIX = "hausnummernzusatz";
    private static final String POSTCODE = "postleitzahl";
    private static final String DISTRICT = "ortsteilname";
    private static final String BOROUGH = "regierungsbezirk";

    /** Properties requested from the layer: the position, the key and the structured address fields. */
    public static final List<String> PROPERTY_NAMES = List.of(
            "iso19112:" + GEOMETRY.getLocalPart(),
            "dog:" + ADDRESS_KEY,
            "dog:" + STREET,
            "dog:" + HOUSE_NUMBER,
            "dog:" + HOUSE_NUMBER_SUFFIX,
            "dog:" + POSTCODE,
            "dog:" + DISTRICT,
            "dog:" + BOROUGH);

    private static final Pattern DISTRICT_PATTERN = Pattern.compile("(.+),OT \\d{4}");
    private static final WfsAddressChecks CHECKS = new WfsAddressChecks(
            List.of(STREET, HOUSE_NUMBER, POSTCODE, DISTRICT, BOROUGH),
            HOUSE_NUMBER,
            POSTCODE,
            GEOMETRY.getLocalPart());

    private final HamburgWfsClient client;
    private final WfsFeatureParser parser;
    private final HamburgBoroughNames boroughNames;
    private final int batchSize;

    /**
     * Creates the source.
     *
     * @param client client of the layer {@link #TYPE_NAME} with the {@link #PROPERTY_NAMES}
     * @param parser parser for namespace {@link #SOURCE_NAMESPACE}, key {@link #ADDRESS_KEY}, geometry {@link
     *     #GEOMETRY} and EPSG:25832
     * @param boroughNames loader of the borough names
     * @param batchSize largest number of addresses per batch, strictly positive
     */
    public HamburgAddressSource(
            HamburgWfsClient client, WfsFeatureParser parser, HamburgBoroughNames boroughNames, int batchSize) {
        this.client = Objects.requireNonNull(client, "client must not be null");
        this.parser = Objects.requireNonNull(parser, "parser must not be null");
        this.boroughNames = Objects.requireNonNull(boroughNames, "boroughNames must not be null");
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize must be positive but was " + batchSize);
        }
        this.batchSize = batchSize;
    }

    /**
     * Loads the borough names, then reads all addresses while the response is parsed and hands them over in
     * batches of the batch size; the last batch holds the rest and no batch is empty.
     *
     * @throws HeatSupplySourceException if the boroughs or the addresses cannot be read, or the number of features
     *     including the skipped ones differs from the hits count
     */
    @Override
    public List<SourceAnomaly> read(Consumer<List<ImportedAddress>> batchConsumer) {
        AddressBatches batches = new AddressBatches(boroughNames.load(), batchConsumer);
        long announcedCount = client.fetchAll(in -> parser.parse(in, batches::add));
        requireAnnouncedCount(batches.featureCount(), announcedCount);
        batches.flush();
        return batches.anomalies();
    }

    private static void requireAnnouncedCount(long parsed, long announced) {
        if (parsed != announced) {
            throw new HeatSupplySourceException(
                    "WFS returned " + parsed + " features but announced " + announced + " in the hits response");
        }
    }

    private static Optional<String> districtOf(WfsFeature feature) {
        Matcher matcher = DISTRICT_PATTERN.matcher(requiredValue(feature, DISTRICT));
        return matcher.matches()
                ? Optional.of(matcher.group(1).strip()).filter(name -> !name.isEmpty())
                : Optional.empty();
    }

    private static String requiredValue(WfsFeature feature, String attribute) {
        return feature.value(attribute).orElseThrow();
    }

    /** Collects the addresses of the parsed features into batches and the anomalies of the skipped ones. */
    private final class AddressBatches {

        private final Map<String, String> boroughNamesByCode;
        private final Consumer<List<ImportedAddress>> batchConsumer;
        private final WKBWriter wkbWriter = new WKBWriter(2);
        private final List<SourceAnomaly> anomalies = new ArrayList<>();
        private List<ImportedAddress> batch = new ArrayList<>();
        private long featureCount;

        AddressBatches(Map<String, String> boroughNamesByCode, Consumer<List<ImportedAddress>> batchConsumer) {
            this.boroughNamesByCode = boroughNamesByCode;
            this.batchConsumer = batchConsumer;
        }

        void add(WfsFeature feature) {
            featureCount++;
            List<SourceAnomaly> problems = anomaliesOf(feature);
            if (!problems.isEmpty()) {
                anomalies.addAll(problems);
                return;
            }
            batch.add(toImportedAddress(feature));
            if (batch.size() == batchSize) {
                flush();
            }
        }

        void flush() {
            if (!batch.isEmpty()) {
                List<ImportedAddress> full = batch;
                batch = new ArrayList<>();
                batchConsumer.accept(full);
            }
        }

        long featureCount() {
            return featureCount;
        }

        List<SourceAnomaly> anomalies() {
            return anomalies;
        }

        /** The missing or invalid values; district and borough are only checked when no value is missing. */
        private List<SourceAnomaly> anomaliesOf(WfsFeature feature) {
            List<SourceAnomaly> problems = new ArrayList<>(CHECKS.anomaliesOf(feature));
            if (problems.stream().anyMatch(problem -> SourceAnomaly.MISSING.equals(problem.value()))) {
                return problems;
            }
            if (districtOf(feature).isEmpty()) {
                problems.add(new SourceAnomaly(feature.areaKey(), DISTRICT, SourceAnomaly.INVALID));
            }
            if (!boroughNamesByCode.containsKey(requiredValue(feature, BOROUGH))) {
                problems.add(new SourceAnomaly(feature.areaKey(), BOROUGH, SourceAnomaly.INVALID));
            }
            return problems;
        }

        private ImportedAddress toImportedAddress(WfsFeature feature) {
            Address address = new Address(
                    City.HAMBURG,
                    feature.areaKey(),
                    requiredValue(feature, STREET),
                    Integer.parseInt(requiredValue(feature, HOUSE_NUMBER)),
                    feature.value(HOUSE_NUMBER_SUFFIX),
                    requiredValue(feature, POSTCODE),
                    districtOf(feature).orElseThrow(),
                    boroughNamesByCode.get(requiredValue(feature, BOROUGH)));
            byte[] wkb = wkbWriter.write(feature.geometry().orElseThrow());
            return new ImportedAddress(address, new AreaGeometry(wkb, SOURCE_SRID));
        }
    }
}
