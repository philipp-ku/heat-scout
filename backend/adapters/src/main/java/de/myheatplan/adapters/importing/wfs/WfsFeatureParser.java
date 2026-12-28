package de.myheatplan.adapters.importing.wfs;

import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import javax.xml.namespace.QName;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.stream.XMLEventFactory;
import javax.xml.stream.XMLEventReader;
import javax.xml.stream.XMLEventWriter;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.events.Attribute;
import javax.xml.stream.events.StartElement;
import javax.xml.stream.events.XMLEvent;
import org.geotools.gml3.v3_2.GMLConfiguration;
import org.geotools.xsd.Parser;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.xml.sax.SAXException;

/**
 * Parses a GML 3.2 {@code wfs:FeatureCollection} into raw features of one source namespace. The attributes are
 * the simple elements of the source namespace; the geometry element is given by its qualified name and may be in
 * another namespace. Elements of other namespaces are skipped.
 *
 * <p>The document is read with StAX; the geometry is parsed with GeoTools and returned as a plain JTS geometry
 * with the SRID of the source: polygons as a {@link MultiPolygon}, points as a {@link Point}. DTDs, external entities and schema locations are
 * ignored, so parsing never accesses the network.
 */
public final class WfsFeatureParser {

    private static final QName MEMBER = new QName(WfsResponses.WFS_NAMESPACE, "member");
    private static final QName SRS_NAME = new QName("srsName");

    private static final XMLInputFactory INPUT_FACTORY = WfsResponses.secureInputFactory();
    private static final XMLOutputFactory OUTPUT_FACTORY = repairingOutputFactory();
    private static final XMLEventFactory EVENT_FACTORY = XMLEventFactory.newFactory();

    private final GMLConfiguration gmlConfiguration = new GMLConfiguration();
    private final String sourceNamespace;
    private final String areaKeyAttribute;
    private final QName geometryElement;
    private final int srid;
    private final Set<String> srsNames;
    private final GeometryFactory geometryFactory;

    /**
     * @param sourceNamespace namespace URI of the feature elements, e.g. {@code waermeplanung}
     * @param areaKeyAttribute name of the attribute that identifies the feature, e.g. {@code schl5} or {@code
     *     adr_ident}
     * @param geometryAttribute name of the geometry attribute in the source namespace, e.g. {@code geom}
     * @param srid EPSG code that every geometry must have
     */
    public WfsFeatureParser(String sourceNamespace, String areaKeyAttribute, String geometryAttribute, int srid) {
        this(sourceNamespace, areaKeyAttribute, new QName(sourceNamespace, geometryAttribute), srid);
    }

    /**
     * @param sourceNamespace namespace URI of the feature elements, e.g. {@code
     *     http://www.adv-online.de/namespaces/adv/dog}
     * @param areaKeyAttribute name of the attribute that identifies the feature, e.g. {@code hausschluessel}
     * @param geometryElement qualified name of the geometry element, which may be in another namespace than the
     *     attributes, e.g. {@code iso19112:position}
     * @param srid EPSG code that every geometry must have
     */
    public WfsFeatureParser(String sourceNamespace, String areaKeyAttribute, QName geometryElement, int srid) {
        this.sourceNamespace = sourceNamespace;
        this.areaKeyAttribute = areaKeyAttribute;
        this.geometryElement = geometryElement;
        this.srid = srid;
        this.srsNames = Set.of(
                "EPSG:" + srid, "urn:ogc:def:crs:EPSG::" + srid, "http://www.opengis.net/def/crs/EPSG/0/" + srid);
        this.geometryFactory = new GeometryFactory(new PrecisionModel(), srid);
    }

    /**
     * Parses all {@code wfs:member} features of the document, in document order.
     *
     * @throws HeatSupplySourceException if the document is not well-formed, a feature has no area key or
     *     a geometry cannot be read or is not in the CRS of the source
     */
    public List<WfsFeature> parse(String featureCollectionXml) {
        List<WfsFeature> features = new ArrayList<>();
        parse(() -> INPUT_FACTORY.createXMLEventReader(new StringReader(featureCollectionXml)), features::add);
        return features;
    }

    /**
     * Parses the {@code wfs:member} features of the document while reading it and passes each one to the
     * consumer, in document order. The stream is not closed. An exception of the consumer stops parsing and
     * propagates unchanged.
     *
     * @throws HeatSupplySourceException if the document is not well-formed, a feature has no area key or
     *     a geometry cannot be read or is not in the CRS of the source
     */
    public void parse(InputStream featureCollectionXml, Consumer<WfsFeature> consumer) {
        parse(() -> INPUT_FACTORY.createXMLEventReader(featureCollectionXml), consumer);
    }

    private void parse(EventReaderOpener opener, Consumer<WfsFeature> consumer) {
        try {
            readMembers(opener.open(), consumer);
        } catch (XMLStreamException e) {
            throw new HeatSupplySourceException("WFS response is not well-formed XML: " + e.getMessage(), e);
        }
    }

    private static XMLOutputFactory repairingOutputFactory() {
        XMLOutputFactory factory = XMLOutputFactory.newFactory();
        factory.setProperty(XMLOutputFactory.IS_REPAIRING_NAMESPACES, true);
        return factory;
    }

    private void readMembers(XMLEventReader reader, Consumer<WfsFeature> consumer) throws XMLStreamException {
        try {
            while (reader.hasNext()) {
                XMLEvent event = reader.nextEvent();
                if (event.isStartElement()
                        && MEMBER.equals(event.asStartElement().getName())) {
                    reader.nextTag();
                    consumer.accept(readFeature(reader));
                }
            }
        } finally {
            reader.close();
        }
    }

    private WfsFeature readFeature(XMLEventReader reader) throws XMLStreamException {
        Map<String, String> values = new HashMap<>();
        Optional<Geometry> geometry = Optional.empty();
        for (XMLEvent event = reader.nextTag(); event.isStartElement(); event = reader.nextTag()) {
            QName name = event.asStartElement().getName();
            if (geometryElement.equals(name)) {
                geometry = Optional.of(readGeometry(reader));
            } else if (sourceNamespace.equals(name.getNamespaceURI())) {
                putIfNotBlank(values, name.getLocalPart(), reader.getElementText());
            } else {
                skipElement(reader);
            }
        }
        String areaKey = requireAreaKey(values.remove(areaKeyAttribute));
        return new WfsFeature(areaKey, values, geometry);
    }

    /** An empty element carries no value, like an absent one (ADR-0004: null → NO_INFORMATION). */
    private static void putIfNotBlank(Map<String, String> values, String name, String text) {
        if (!text.isBlank()) {
            values.put(name, text.strip());
        }
    }

    private String requireAreaKey(String areaKey) {
        if (areaKey == null || areaKey.isBlank()) {
            throw new HeatSupplySourceException("WFS feature without area key " + areaKeyAttribute);
        }
        return areaKey;
    }

    private static void skipElement(XMLEventReader reader) throws XMLStreamException {
        for (int depth = 1; depth > 0; ) {
            depth += depthChange(reader.nextEvent());
        }
    }

    private static int depthChange(XMLEvent event) {
        if (event.isStartElement()) {
            return 1;
        }
        return event.isEndElement() ? -1 : 0;
    }

    private Geometry readGeometry(XMLEventReader reader) throws XMLStreamException {
        XMLEvent content = reader.nextTag();
        if (!content.isStartElement()) {
            throw new HeatSupplySourceException("WFS feature has an empty geometry element");
        }
        StartElement geometryElement = content.asStartElement();
        requireSourceSrs(geometryElement);
        String fragment = copyElement(withoutSrsName(geometryElement), reader);
        reader.nextTag();
        return toJts(parseGml(fragment));
    }

    private void requireSourceSrs(StartElement geometryElement) {
        Attribute srsName = geometryElement.getAttributeByName(SRS_NAME);
        if (srsName == null || !srsNames.contains(srsName.getValue())) {
            throw new HeatSupplySourceException("WFS geometry is not in EPSG:" + srid + " but in "
                    + (srsName == null ? "no CRS" : srsName.getValue()));
        }
    }

    private static StartElement withoutSrsName(StartElement element) {
        List<Attribute> attributes = new ArrayList<>();
        for (Iterator<Attribute> it = element.getAttributes(); it.hasNext(); ) {
            Attribute attribute = it.next();
            if (!SRS_NAME.equals(attribute.getName())) {
                attributes.add(attribute);
            }
        }
        return EVENT_FACTORY.createStartElement(element.getName(), attributes.iterator(), element.getNamespaces());
    }

    /** Serialises the element whose start was already read, up to and including its end tag. */
    private static String copyElement(StartElement start, XMLEventReader reader) throws XMLStreamException {
        StringWriter fragment = new StringWriter();
        XMLEventWriter writer = OUTPUT_FACTORY.createXMLEventWriter(fragment);
        writer.add(start);
        for (int depth = 1; depth > 0; ) {
            XMLEvent event = reader.nextEvent();
            depth += depthChange(event);
            writer.add(event);
        }
        writer.close();
        return fragment.toString();
    }

    private Object parseGml(String fragment) {
        Parser gmlParser = new Parser(gmlConfiguration);
        gmlParser.setAllowDTD(false);
        try {
            return gmlParser.parse(new StringReader(fragment));
        } catch (IOException | SAXException | ParserConfigurationException | RuntimeException e) {
            throw new HeatSupplySourceException("WFS geometry cannot be read: " + e.getMessage(), e);
        }
    }

    /** Copies the GeoTools result into a plain JTS point or multi polygon. */
    private Geometry toJts(Object parsed) {
        if (parsed instanceof Point point) {
            return geometryFactory.createPoint(point.getCoordinate());
        }
        return toMultiPolygon(parsed);
    }

    /** Copies a polygon or multi polygon into a plain JTS multi polygon; a single polygon is wrapped. */
    private MultiPolygon toMultiPolygon(Object parsed) {
        Polygon[] polygons = polygonsOf(parsed).stream().map(this::copyPolygon).toArray(Polygon[]::new);
        return geometryFactory.createMultiPolygon(polygons);
    }

    private static List<Polygon> polygonsOf(Object parsed) {
        if (parsed instanceof Polygon polygon) {
            return List.of(polygon);
        }
        if (parsed instanceof MultiPolygon multiPolygon) {
            return IntStream.range(0, multiPolygon.getNumGeometries())
                    .mapToObj(index -> (Polygon) multiPolygon.getGeometryN(index))
                    .toList();
        }
        throw new HeatSupplySourceException("WFS geometry is not a point, polygon or multi polygon but " + parsed);
    }

    private Polygon copyPolygon(Polygon polygon) {
        LinearRing[] holes = new LinearRing[polygon.getNumInteriorRing()];
        for (int i = 0; i < holes.length; i++) {
            holes[i] = copyRing(polygon.getInteriorRingN(i));
        }
        return geometryFactory.createPolygon(copyRing(polygon.getExteriorRing()), holes);
    }

    private LinearRing copyRing(LinearRing ring) {
        return geometryFactory.createLinearRing(ring.getCoordinates());
    }

    /** Creates the StAX reader for one document. */
    @FunctionalInterface
    private interface EventReaderOpener {
        XMLEventReader open() throws XMLStreamException;
    }
}
