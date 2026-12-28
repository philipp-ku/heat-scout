package de.myheatplan.adapters.importing.hamburg;

import de.myheatplan.adapters.importing.wfs.WfsResponses;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Loads the names of the Hamburg boroughs (Bezirke) from the layer {@code dog:Regierungsbezirke} of {@code
 * HH_WFS_DOG} (DS-HH-05): the code {@code dog:regierungsbezirk} and the display name {@code
 * iso19112:geographicIdentifier} of each feature. An incomplete or inconsistent response fails the run; the
 * exception names no value.
 */
public final class HamburgBoroughNames {

    /** Layer of the boroughs. */
    public static final String TYPE_NAME = "dog:Regierungsbezirke";

    /** Properties requested from the layer: the display name and the code. */
    public static final List<String> PROPERTY_NAMES = List.of("iso19112:geographicIdentifier", "dog:regierungsbezirk");

    private static final QName MEMBER = new QName("http://www.opengis.net/wfs/2.0", "member");
    private static final QName CODE = new QName(HamburgAddressSource.SOURCE_NAMESPACE, "regierungsbezirk");
    private static final QName NAME = new QName("http://www.opengis.net/iso19112", "geographicIdentifier");
    private static final XMLInputFactory INPUT_FACTORY = WfsResponses.secureInputFactory();

    private final HamburgWfsClient client;

    /**
     * Creates the loader.
     *
     * @param client client of the layer {@link #TYPE_NAME} with the {@link #PROPERTY_NAMES}
     */
    public HamburgBoroughNames(HamburgWfsClient client) {
        this.client = Objects.requireNonNull(client, "client must not be null");
    }

    /**
     * Loads the borough names by code.
     *
     * @return the display name of each borough by its code, e.g. {@code 1} → {@code Hamburg-Mitte}
     * @throws HeatSupplySourceException if the layer cannot be read, is empty, a borough has no code or no name,
     *     a code occurs twice or the number of boroughs differs from the hits count
     */
    public Map<String, String> load() {
        Map<String, String> namesByCode = new HashMap<>();
        long announcedCount = client.fetchAll(in -> readBoroughs(in, namesByCode));
        if (namesByCode.isEmpty()) {
            throw new HeatSupplySourceException("WFS layer " + TYPE_NAME + " has no borough");
        }
        if (namesByCode.size() != announcedCount) {
            throw new HeatSupplySourceException("WFS returned " + namesByCode.size() + " boroughs but announced "
                    + announcedCount + " in the hits response");
        }
        return Map.copyOf(namesByCode);
    }

    private static void readBoroughs(InputStream in, Map<String, String> namesByCode) {
        try {
            XMLStreamReader reader = INPUT_FACTORY.createXMLStreamReader(in);
            try {
                readMembers(reader, namesByCode);
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            throw new HeatSupplySourceException("WFS response is not well-formed XML: " + e.getMessage(), e);
        }
    }

    private static void readMembers(XMLStreamReader reader, Map<String, String> namesByCode) throws XMLStreamException {
        String code = null;
        String name = null;
        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT && CODE.equals(reader.getName())) {
                code = reader.getElementText().strip();
            } else if (event == XMLStreamConstants.START_ELEMENT && NAME.equals(reader.getName())) {
                name = reader.getElementText().strip();
            } else if (event == XMLStreamConstants.END_ELEMENT && MEMBER.equals(reader.getName())) {
                add(namesByCode, code, name);
                code = null;
                name = null;
            }
        }
    }

    private static void add(Map<String, String> namesByCode, String code, String name) {
        if (code == null || code.isEmpty()) {
            throw new HeatSupplySourceException("WFS layer " + TYPE_NAME + " has a borough without code");
        }
        if (name == null || name.isEmpty()) {
            throw new HeatSupplySourceException("WFS layer " + TYPE_NAME + " has a borough without name");
        }
        if (namesByCode.putIfAbsent(code, name) != null) {
            throw new HeatSupplySourceException("WFS layer " + TYPE_NAME + " has a borough code more than once");
        }
    }
}
