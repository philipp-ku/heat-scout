package de.heatscout.adapters.importing.berlin;

import de.heatscout.usecases.importing.HeatSupplySourceException;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.MultiPolygon;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.xml.sax.SAXException;

/**
 * Parses a GML 3.2 {@code wfs:FeatureCollection} of the Berlin heat planning WFS into raw features.
 *
 * <p>The document is read with StAX; the geometry ({@code geom}) is parsed with GeoTools and returned as
 * a plain JTS {@link MultiPolygon} in EPSG:25833. DTDs, external entities and schema locations are
 * ignored, so parsing never accesses the network.
 */
public final class BerlinWfsFeatureParser {

    static final String WFS_NAMESPACE = "http://www.opengis.net/wfs/2.0";
    static final String SOURCE_NAMESPACE = "waermeplanung";

    private static final int SOURCE_SRID = 25833;
    private static final Set<String> SOURCE_SRS_NAMES =
            Set.of("urn:ogc:def:crs:EPSG::25833", "EPSG:25833", "http://www.opengis.net/def/crs/EPSG/0/25833");
    private static final QName MEMBER = new QName(WFS_NAMESPACE, "member");
    private static final String AREA_KEY = "schl5";
    private static final String GEOMETRY = "geom";
    private static final QName SRS_NAME = new QName("srsName");

    private static final XMLInputFactory INPUT_FACTORY = secureInputFactory();
    private static final XMLOutputFactory OUTPUT_FACTORY = repairingOutputFactory();
    private static final XMLEventFactory EVENT_FACTORY = XMLEventFactory.newFactory();

    private final GMLConfiguration gmlConfiguration = new GMLConfiguration();
    private final GeometryFactory geometryFactory = new GeometryFactory(new PrecisionModel(), SOURCE_SRID);

    /**
     * Parses all {@code wfs:member} features of the document, in document order.
     *
     * @throws HeatSupplySourceException if the document is not well-formed, a feature has no area key or
     *     a geometry cannot be read or is not in EPSG:25833
     */
    public List<BerlinWfsFeature> parse(String featureCollectionXml) {
        try {
            XMLEventReader reader = INPUT_FACTORY.createXMLEventReader(new StringReader(featureCollectionXml));
            try {
                return readMembers(reader);
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            throw new HeatSupplySourceException("WFS response is not well-formed XML: " + e.getMessage(), e);
        }
    }

    /** StAX input factory without DTD and external entity support. */
    static XMLInputFactory secureInputFactory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_NAMESPACE_AWARE, true);
        factory.setProperty(XMLInputFactory.IS_COALESCING, true);
        return factory;
    }

    private static XMLOutputFactory repairingOutputFactory() {
        XMLOutputFactory factory = XMLOutputFactory.newFactory();
        factory.setProperty(XMLOutputFactory.IS_REPAIRING_NAMESPACES, true);
        return factory;
    }

    private List<BerlinWfsFeature> readMembers(XMLEventReader reader) throws XMLStreamException {
        List<BerlinWfsFeature> features = new ArrayList<>();
        while (reader.hasNext()) {
            XMLEvent event = reader.nextEvent();
            if (event.isStartElement() && MEMBER.equals(event.asStartElement().getName())) {
                reader.nextTag();
                features.add(readFeature(reader));
            }
        }
        return features;
    }

    private BerlinWfsFeature readFeature(XMLEventReader reader) throws XMLStreamException {
        Map<String, String> values = new HashMap<>();
        Optional<MultiPolygon> geometry = Optional.empty();
        for (XMLEvent event = reader.nextTag(); event.isStartElement(); event = reader.nextTag()) {
            StartElement child = event.asStartElement();
            String name = child.getName().getLocalPart();
            if (!SOURCE_NAMESPACE.equals(child.getName().getNamespaceURI())) {
                skipElement(reader);
            } else if (GEOMETRY.equals(name)) {
                geometry = Optional.of(readGeometry(reader));
            } else {
                putIfNotBlank(values, name, reader.getElementText());
            }
        }
        String areaKey = requireAreaKey(values.remove(AREA_KEY));
        return new BerlinWfsFeature(areaKey, values, geometry);
    }

    /** An empty element carries no value, like an absent one (ADR-0004: null → NO_INFORMATION). */
    private static void putIfNotBlank(Map<String, String> values, String name, String text) {
        if (!text.isBlank()) {
            values.put(name, text.strip());
        }
    }

    private static String requireAreaKey(String areaKey) {
        if (areaKey == null || areaKey.isBlank()) {
            throw new HeatSupplySourceException("WFS feature without area key " + AREA_KEY);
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

    private MultiPolygon readGeometry(XMLEventReader reader) throws XMLStreamException {
        XMLEvent content = reader.nextTag();
        if (!content.isStartElement()) {
            throw new HeatSupplySourceException("WFS feature has an empty geometry element");
        }
        StartElement geometryElement = content.asStartElement();
        requireSourceSrs(geometryElement);
        String fragment = copyElement(withoutSrsName(geometryElement), reader);
        reader.nextTag();
        return toMultiPolygon(parseGml(fragment));
    }

    private static void requireSourceSrs(StartElement geometryElement) {
        Attribute srsName = geometryElement.getAttributeByName(SRS_NAME);
        if (srsName == null || !SOURCE_SRS_NAMES.contains(srsName.getValue())) {
            throw new HeatSupplySourceException("WFS geometry is not in EPSG:" + SOURCE_SRID + " but in "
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

    /** Copies the GeoTools result into a plain JTS multi polygon; a single polygon is wrapped. */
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
        throw new HeatSupplySourceException("WFS geometry is not a polygon or multi polygon but " + parsed);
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
}
