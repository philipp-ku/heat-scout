package de.heatscout.adapters.importing.wfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowable;

import de.heatscout.adapters.importing.berlin.WfsFixtures;
import de.heatscout.adapters.importing.hamburg.HamburgWfsFixtures;
import de.heatscout.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.heatscout.usecases.importing.HeatSupplySourceException;
import java.io.StringReader;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WfsResponsesTest {

    private static final String VALUE_COLLECTION = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<wfs:ValueCollection xmlns:wfs=\"http://www.opengis.net/wfs/2.0\""
            + " numberMatched=\"0\" numberReturned=\"0\"/>";
    private static final String SECRET = "secret-from-the-entity-server";

    @Test
    void given_the_recorded_hamburg_hits_response_when_reading_the_header_then_number_matched_is_the_count() {
        var header = WfsResponses.header(HamburgWfsFixtures.load(HamburgWfsFixtures.HITS));

        assertThat(header.numberMatched()).isEqualTo("26160");
        assertThat(header.numberReturned()).isEqualTo("0");
    }

    @Test
    void given_a_recorded_hamburg_get_feature_response_when_reading_the_header_then_the_raw_values_are_returned() {
        var header = WfsResponses.header(HamburgWfsFixtures.load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE));

        assertThat(header.numberMatched()).isEqualTo("unknown");
        assertThat(header.numberReturned()).isEqualTo("0");
    }

    @Test
    void given_a_recorded_berlin_page_with_next_when_reading_the_header_then_both_paging_values_are_returned() {
        var header = WfsResponses.header(WfsFixtures.load(WfsFixtures.AA_PAGE_WITH_NEXT));

        assertThat(header.numberMatched()).isEqualTo("26397");
        assertThat(header.numberReturned()).isEqualTo("2");
    }

    @Test
    void given_a_recorded_hamburg_exception_report_when_reading_the_header_then_it_fails_with_the_exception_text() {
        String report = HamburgWfsFixtures.load(HamburgWfsFixtures.EXCEPTION_REPORT_UNKNOWN_TYPE);

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> WfsResponses.header(report))
                .withMessageContaining(HamburgWfsFixtures.UNKNOWN_TYPE_TEXT);
    }

    @Test
    void given_a_recorded_berlin_exception_report_when_reading_the_header_then_it_fails_with_the_exception_text() {
        String report = WfsFixtures.load(WfsFixtures.EXCEPTION_REPORT_UNKNOWN_TYPE);

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> WfsResponses.header(report))
                .withMessageContaining("Feature type waermeplanung:does_not_exist unknown");
    }

    @Test
    void given_well_formed_xml_whose_root_is_not_a_feature_collection_when_reading_the_header_then_it_fails() {
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> WfsResponses.header(VALUE_COLLECTION));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Service temporarily unavailable", "", "<wfs:FeatureCollection xmlns:wfs="})
    void given_a_body_that_is_not_well_formed_xml_when_reading_the_header_then_it_fails(String body) {
        assertThatExceptionOfType(HeatSupplySourceException.class).isThrownBy(() -> WfsResponses.header(body));
    }

    @Test
    void given_the_recorded_hamburg_exception_report_when_looking_for_its_text_then_it_is_returned() {
        String report = HamburgWfsFixtures.load(HamburgWfsFixtures.EXCEPTION_REPORT_UNKNOWN_TYPE);

        assertThat(WfsResponses.exceptionTextOf(report)).contains(HamburgWfsFixtures.UNKNOWN_TYPE_TEXT);
    }

    @Test
    void given_the_recorded_berlin_exception_report_when_looking_for_its_text_then_it_is_returned() {
        String report = WfsFixtures.load(WfsFixtures.EXCEPTION_REPORT_UNKNOWN_TYPE);

        assertThat(WfsResponses.exceptionTextOf(report)).contains("Feature type waermeplanung:does_not_exist unknown");
    }

    @Test
    void given_a_feature_collection_when_looking_for_an_exception_text_then_it_is_absent() {
        String featureCollection = HamburgWfsFixtures.load(HamburgWfsFixtures.HITS);

        assertThat(WfsResponses.exceptionTextOf(featureCollection)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Internal Server Error", "", "<ows:ExceptionReport"})
    void given_a_body_that_is_not_well_formed_xml_when_looking_for_an_exception_text_then_it_is_absent(String body) {
        assertThat(WfsResponses.exceptionTextOf(body)).isEmpty();
    }

    @Test
    void given_the_secure_input_factory_then_dtds_and_external_entities_are_off_and_namespaces_and_coalescing_on() {
        XMLInputFactory factory = WfsResponses.secureInputFactory();

        assertThat(factory.getProperty(XMLInputFactory.SUPPORT_DTD)).isEqualTo(false);
        assertThat(factory.getProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES))
                .isEqualTo(false);
        assertThat(factory.getProperty(XMLInputFactory.IS_NAMESPACE_AWARE)).isEqualTo(true);
        assertThat(factory.getProperty(XMLInputFactory.IS_COALESCING)).isEqualTo(true);
    }

    @Test
    void given_an_external_entity_when_read_with_the_secure_input_factory_then_it_is_not_resolved_over_the_network() {
        try (WfsStubServer entityServer = WfsStubServer.start(request -> StubResponse.ok(SECRET))) {
            String xml = "<?xml version=\"1.0\"?>"
                    + "<!DOCTYPE root [<!ENTITY external SYSTEM \"" + entityServer.baseUrl() + "\">]>"
                    + "<root>&external;</root>";

            StringBuilder text = new StringBuilder();
            catchThrowable(() -> readText(WfsResponses.secureInputFactory(), xml, text));

            assertThat(text.toString()).doesNotContain(SECRET);
            assertThat(entityServer.requests()).isEmpty();
        }
    }

    @Test
    void given_an_external_dtd_when_read_with_the_secure_input_factory_then_the_dtd_is_not_fetched() {
        try (WfsStubServer dtdServer = WfsStubServer.start(request -> StubResponse.ok("<!ELEMENT root ANY>"))) {
            String xml = "<?xml version=\"1.0\"?>"
                    + "<!DOCTYPE root SYSTEM \"" + dtdServer.baseUrl() + "\">"
                    + "<root>text</root>";

            catchThrowable(() -> readText(WfsResponses.secureInputFactory(), xml, new StringBuilder()));

            assertThat(dtdServer.requests()).isEmpty();
        }
    }

    /** Reads all character data of the document into {@code text}; stops at the first parse error. */
    private static void readText(XMLInputFactory factory, String xml, StringBuilder text) throws XMLStreamException {
        XMLStreamReader reader = factory.createXMLStreamReader(new StringReader(xml));
        try {
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.ENTITY_REFERENCE) {
                    text.append(reader.getText());
                }
            }
        } finally {
            reader.close();
        }
    }
}
