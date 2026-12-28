package de.myheatplan.usecases.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

/**
 * Geometry-neutral location of a lookup as WKB in EPSG:4326 (#72 criterion 6, R-005): not empty, defensively
 * copied, compared by content, and its {@code toString} never shows the coordinates (NFR-001, NFR-002).
 */
class LookupLocationTest {

    private static final double LONGITUDE = 13.40123;
    private static final double LATITUDE = 52.51234;

    @Test
    void given_null_wkb_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new LookupLocation(null));
    }

    @Test
    void given_empty_wkb_when_created_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new LookupLocation(new byte[0]));
    }

    @Test
    void given_wkb_that_is_changed_after_creation_when_reading_it_then_the_location_is_unchanged() {
        byte[] wkb = pointWkb(LONGITUDE, LATITUDE);
        LookupLocation location = new LookupLocation(wkb);

        wkb[wkb.length - 1] ^= 0x7f;

        assertThat(location.wkb()).isEqualTo(pointWkb(LONGITUDE, LATITUDE));
    }

    @Test
    void given_a_location_when_changing_the_returned_wkb_then_the_location_is_unchanged() {
        LookupLocation location = new LookupLocation(pointWkb(LONGITUDE, LATITUDE));

        location.wkb()[0] = 0;

        assertThat(location.wkb()).isEqualTo(pointWkb(LONGITUDE, LATITUDE));
    }

    @Test
    void given_two_locations_with_the_same_wkb_when_comparing_then_they_are_equal_with_the_same_hash_code() {
        LookupLocation first = new LookupLocation(pointWkb(LONGITUDE, LATITUDE));
        LookupLocation second = new LookupLocation(pointWkb(LONGITUDE, LATITUDE));

        assertThat(first).isEqualTo(second);
        assertThat(first.hashCode()).isEqualTo(second.hashCode());
    }

    @Test
    void given_two_locations_with_different_wkb_when_comparing_then_they_are_not_equal() {
        LookupLocation first = new LookupLocation(pointWkb(LONGITUDE, LATITUDE));
        LookupLocation second = new LookupLocation(pointWkb(LONGITUDE, 52.51235));

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void given_a_location_when_converted_to_a_string_then_it_shows_only_the_byte_count() {
        byte[] wkb = pointWkb(LONGITUDE, LATITUDE);

        String text = new LookupLocation(wkb).toString();

        assertThat(text)
                .contains(wkb.length + " bytes")
                .doesNotContain("13.4012", "52.5123")
                .doesNotContainIgnoringCase(HexFormat.of().formatHex(wkb, 5, 13))
                .doesNotContain(Arrays.toString(wkb));
    }

    /** WKB of a point (little endian, geometry type 1), 21 bytes. */
    private static byte[] pointWkb(double x, double y) {
        return ByteBuffer.allocate(21)
                .order(ByteOrder.LITTLE_ENDIAN)
                .put((byte) 1)
                .putInt(1)
                .putDouble(x)
                .putDouble(y)
                .array();
    }
}
