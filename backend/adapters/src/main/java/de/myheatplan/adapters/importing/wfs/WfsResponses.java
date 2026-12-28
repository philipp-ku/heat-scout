package de.myheatplan.adapters.importing.wfs;

import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/** Reads the root element of WFS 2.0 responses: feature collection headers and exception reports. */
public final class WfsResponses {

    static final String WFS_NAMESPACE = "http://www.opengis.net/wfs/2.0";

    private static final String OWS_NAMESPACE = "http://www.opengis.net/ows/1.1";
    private static final QName FEATURE_COLLECTION = new QName(WFS_NAMESPACE, "FeatureCollection");
    private static final QName EXCEPTION_REPORT = new QName(OWS_NAMESPACE, "ExceptionReport");
    private static final QName EXCEPTION_TEXT = new QName(OWS_NAMESPACE, "ExceptionText");
    private static final String MAX_GENERAL_ENTITY_SIZE_LIMIT = "jdk.xml.maxGeneralEntitySizeLimit";
    private static final String TOTAL_ENTITY_SIZE_LIMIT = "jdk.xml.totalEntitySizeLimit";
    private static final String NO_LIMIT = "0";
    private static final XMLInputFactory INPUT_FACTORY = secureInputFactory();

    private WfsResponses() {}

    /**
     * StAX input factory without DTD and external entity support, namespace aware and coalescing.
     *
     * <p>Without a DTD only the predefined entities ({@code &amp;}, {@code &lt;}, …) can occur, so the JDK size
     * limits for general entities are lifted: the JDK counts every predefined reference against them, and large WFS
     * responses such as {@code HH_WFS_DOG} exceed the default of 100,000.
     */
    public static XMLInputFactory secureInputFactory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(MAX_GENERAL_ENTITY_SIZE_LIMIT, NO_LIMIT);
        factory.setProperty(TOTAL_ENTITY_SIZE_LIMIT, NO_LIMIT);
        factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true);
        factory.setProperty(XMLInputFactory.IS_COALESCING, true);
        return factory;
    }

    /**
     * Reads the paging attributes of a {@code wfs:FeatureCollection} root element. Only the root element is
     * read, so a large body is not parsed completely.
     *
     * @throws HeatSupplySourceException if the body is an exception report, has another root element or is
     *     not well-formed XML
     */
    public static FeatureCollectionHeader header(String body) {
        try {
            return headerOf(INPUT_FACTORY.createXMLStreamReader(new StringReader(body)));
        } catch (XMLStreamException e) {
            throw notWellFormed(e);
        }
    }

    /**
     * Reads the paging attributes of a {@code wfs:FeatureCollection} root element from a stream. Only the
     * beginning of the stream up to the root element is consumed; the stream is not closed.
     *
     * @throws HeatSupplySourceException if the body is an exception report, has another root element or is
     *     not well-formed XML
     */
    public static FeatureCollectionHeader header(InputStream body) {
        try {
            return headerOf(INPUT_FACTORY.createXMLStreamReader(body));
        } catch (XMLStreamException e) {
            throw notWellFormed(e);
        }
    }

    /** Returns the texts of an {@code ows:ExceptionReport}; empty for any other or malformed body. */
    public static Optional<String> exceptionTextOf(String body) {
        try {
            XMLStreamReader reader = INPUT_FACTORY.createXMLStreamReader(new StringReader(body));
            try {
                reader.nextTag();
                return EXCEPTION_REPORT.equals(reader.getName())
                        ? Optional.of(exceptionTexts(reader))
                        : Optional.empty();
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            return Optional.empty();
        }
    }

    private static FeatureCollectionHeader headerOf(XMLStreamReader reader) throws XMLStreamException {
        try {
            reader.nextTag();
            return rootHeader(reader);
        } finally {
            reader.close();
        }
    }

    private static FeatureCollectionHeader rootHeader(XMLStreamReader root) throws XMLStreamException {
        if (EXCEPTION_REPORT.equals(root.getName())) {
            throw new HeatSupplySourceException("WFS answered with an exception report: " + exceptionTexts(root));
        }
        if (!FEATURE_COLLECTION.equals(root.getName())) {
            throw new HeatSupplySourceException("WFS response is not a wfs:FeatureCollection but " + root.getName());
        }
        return new FeatureCollectionHeader(
                root.getAttributeValue(null, "numberMatched"), root.getAttributeValue(null, "numberReturned"));
    }

    private static HeatSupplySourceException notWellFormed(XMLStreamException e) {
        return new HeatSupplySourceException("WFS response is not well-formed XML: " + e.getMessage(), e);
    }

    private static String exceptionTexts(XMLStreamReader reader) throws XMLStreamException {
        List<String> texts = new ArrayList<>();
        while (reader.hasNext()) {
            if (reader.next() == XMLStreamConstants.START_ELEMENT && EXCEPTION_TEXT.equals(reader.getName())) {
                texts.add(reader.getElementText().strip());
            }
        }
        return String.join("; ", texts);
    }

    /**
     * Paging attributes of a {@code wfs:FeatureCollection} as found in the source.
     *
     * @param numberMatched raw {@code numberMatched}, e.g. a number or {@code unknown}; null if absent
     * @param numberReturned raw {@code numberReturned}; null if absent
     */
    public record FeatureCollectionHeader(String numberMatched, String numberReturned) {}
}
