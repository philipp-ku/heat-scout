package de.myheatplan.adapters.importing.wfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowable;

import de.myheatplan.adapters.importing.berlin.WfsFixtures;
import de.myheatplan.adapters.importing.hamburg.HamburgWfsFixtures;
import de.myheatplan.adapters.importing.wfs.WfsStubServer.StubResponse;
import de.myheatplan.usecases.importing.HeatSupplySourceException;
import java.io.ByteArrayInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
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
    void
            given_the_recorded_hamburg_hits_response_as_a_stream_when_reading_the_header_then_number_matched_is_the_count() {
        var header = WfsResponses.header(streamOf(HamburgWfsFixtures.load(HamburgWfsFixtures.HITS)));

        assertThat(header.numberMatched()).isEqualTo("26160");
        assertThat(header.numberReturned()).isEqualTo("0");
    }

    @Test
    void
            given_a_recorded_hamburg_get_feature_response_as_a_stream_when_reading_the_header_then_raw_values_are_returned() {
        var header =
                WfsResponses.header(streamOf(HamburgWfsFixtures.load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE)));

        assertThat(header.numberMatched()).isEqualTo("unknown");
        assertThat(header.numberReturned()).isEqualTo("0");
    }

    @Test
    void given_a_recorded_hamburg_exception_report_as_a_stream_when_reading_the_header_then_it_fails_with_its_text() {
        InputStream report = streamOf(HamburgWfsFixtures.load(HamburgWfsFixtures.EXCEPTION_REPORT_UNKNOWN_TYPE));

        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> WfsResponses.header(report))
                .withMessageContaining(HamburgWfsFixtures.UNKNOWN_TYPE_TEXT);
    }

    @Test
    void given_a_stream_whose_root_is_not_a_feature_collection_when_reading_the_header_then_it_fails() {
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> WfsResponses.header(streamOf(VALUE_COLLECTION)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Service temporarily unavailable", "", "<wfs:FeatureCollection xmlns:wfs="})
    void given_a_stream_that_is_not_well_formed_xml_when_reading_the_header_then_it_fails(String body) {
        assertThatExceptionOfType(HeatSupplySourceException.class)
                .isThrownBy(() -> WfsResponses.header(streamOf(body)));
    }

    @Test
    void given_a_large_get_feature_stream_when_reading_the_header_then_only_the_beginning_is_read_and_the_rest_remains()
            throws IOException {
        String largeResponse = largeHamburgFeatureCollection();
        byte[] bytes = largeResponse.getBytes(StandardCharsets.UTF_8);
        CountingInputStream stream = new CountingInputStream(new ByteArrayInputStream(bytes));

        var header = WfsResponses.header(stream);

        assertThat(header.numberMatched()).isEqualTo("unknown");
        assertThat(stream.bytesRead()).as("bytes read for the header").isLessThan(bytes.length / 10);
        assertThat(stream.read()).as("stream still has content").isNotEqualTo(-1);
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
    void given_more_predefined_entity_references_than_the_jdk_default_limit_when_read_then_all_are_resolved()
            throws XMLStreamException {
        // HH_WFS_DOG writes several &amp; per feature into xlink:href; JDK 25 counts them against
        // jdk.xml.maxGeneralEntitySizeLimit (default 100,000), which aborted the first real Hamburg address run.
        int references = 150_000;
        String xml = "<root>" + "&amp;".repeat(references) + "</root>";

        StringBuilder text = new StringBuilder();
        readText(WfsResponses.secureInputFactory(), xml, text);

        assertThat(text).hasSize(references);
        assertThat(text.chars().allMatch(character -> character == '&')).isTrue();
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

    private static InputStream streamOf(String body) {
        return new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));
    }

    /** The recorded Hamburg GetFeature response with its eight members repeated 100 times (about 2 MB). */
    private static String largeHamburgFeatureCollection() {
        List<String> recorded = WfsXml.members(HamburgWfsFixtures.load(HamburgWfsFixtures.TARGET_ONE_AREA_PER_VALUE));
        List<String> members = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            members.addAll(recorded);
        }
        return HamburgWfsFixtures.featureCollection(members);
    }

    /** Counts the bytes read through it. */
    private static final class CountingInputStream extends FilterInputStream {

        private long bytesRead;

        CountingInputStream(InputStream in) {
            super(in);
        }

        long bytesRead() {
            return bytesRead;
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value >= 0) {
                bytesRead++;
            }
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int count = super.read(buffer, offset, length);
            if (count > 0) {
                bytesRead += count;
            }
            return count;
        }

        @Override
        public long skip(long n) throws IOException {
            long skipped = super.skip(n);
            bytesRead += skipped;
            return skipped;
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
