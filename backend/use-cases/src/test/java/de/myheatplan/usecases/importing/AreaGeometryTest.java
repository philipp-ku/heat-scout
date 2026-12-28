package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AreaGeometryTest {

    private static final int SRID = 25833;

    /** WKB of POINT(1 2) in little endian; 21 bytes. The content is irrelevant for the record. */
    private static byte[] pointWkb() {
        return new byte[] {1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, (byte) 0xF0, 0x3F, 0, 0, 0, 0, 0, 0, 0, 0x40};
    }

    @Test
    void given_wkb_and_srid_when_created_then_both_are_kept() {
        AreaGeometry geometry = new AreaGeometry(pointWkb(), SRID);

        assertThat(geometry.wkb()).containsExactly(pointWkb());
        assertThat(geometry.srid()).isEqualTo(SRID);
    }

    @Test
    void given_null_wkb_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new AreaGeometry(null, SRID));
    }

    @Test
    void given_empty_wkb_when_created_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new AreaGeometry(new byte[0], SRID));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void given_a_non_positive_srid_when_created_then_it_fails(int srid) {
        assertThatIllegalArgumentException().isThrownBy(() -> new AreaGeometry(pointWkb(), srid));
    }

    @Test
    void given_the_input_array_is_modified_after_creation_when_reading_wkb_then_the_original_bytes_are_returned() {
        byte[] input = pointWkb();
        AreaGeometry geometry = new AreaGeometry(input, SRID);

        Arrays.fill(input, (byte) 7);

        assertThat(geometry.wkb()).containsExactly(pointWkb());
    }

    @Test
    void given_the_returned_array_is_modified_when_reading_wkb_again_then_the_original_bytes_are_returned() {
        AreaGeometry geometry = new AreaGeometry(pointWkb(), SRID);

        Arrays.fill(geometry.wkb(), (byte) 7);

        assertThat(geometry.wkb()).containsExactly(pointWkb());
    }

    @Test
    void given_two_geometries_with_equal_content_in_different_arrays_when_compared_then_they_are_equal() {
        AreaGeometry first = new AreaGeometry(pointWkb(), SRID);
        AreaGeometry second = new AreaGeometry(pointWkb(), SRID);

        assertThat(first).isEqualTo(second);
        assertThat(first.hashCode()).isEqualTo(second.hashCode());
    }

    @Test
    void given_different_wkb_when_compared_then_they_are_not_equal() {
        byte[] otherWkb = pointWkb();
        otherWkb[otherWkb.length - 1] = 0x41;

        assertThat(new AreaGeometry(pointWkb(), SRID)).isNotEqualTo(new AreaGeometry(otherWkb, SRID));
    }

    @Test
    void given_a_different_srid_when_compared_then_they_are_not_equal() {
        assertThat(new AreaGeometry(pointWkb(), SRID)).isNotEqualTo(new AreaGeometry(pointWkb(), 4326));
    }

    @Test
    void given_null_or_another_type_when_compared_then_they_are_not_equal() {
        AreaGeometry geometry = new AreaGeometry(pointWkb(), SRID);

        assertThat(geometry.equals(null)).isFalse();
        assertThat(geometry.equals("not a geometry")).isFalse();
    }

    @Test
    void given_a_geometry_when_converted_to_string_then_it_shows_srid_and_size_but_not_the_bytes() {
        AreaGeometry geometry = new AreaGeometry(pointWkb(), SRID);

        assertThat(geometry.toString())
                .contains("25833")
                .contains("21 bytes")
                .doesNotContain(Arrays.toString(pointWkb()))
                .doesNotContain("[B@");
    }
}
