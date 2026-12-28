package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import de.myheatplan.domain.shared.address.Address;
import de.myheatplan.domain.shared.heatsupply.City;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Unit test of an address read from a source together with its point geometry as WKB in the CRS of the source
 * (#69). The geometry is an {@link AreaGeometry}, which already copies its WKB defensively.
 */
class ImportedAddressTest {

    private static final Address ADDRESS =
            new Address(City.BERLIN, "0000144008", "Rathausstraße", 15, Optional.empty(), "10178", "Mitte", "Mitte");
    private static final byte[] POINT_WKB = {1, 1, 0, 0, 0, 7, 7, 7};

    @Test
    void given_an_address_and_a_point_geometry_when_created_then_both_are_kept() {
        AreaGeometry geometry = new AreaGeometry(POINT_WKB, 25833);

        ImportedAddress imported = new ImportedAddress(ADDRESS, geometry);

        assertThat(imported.address()).isEqualTo(ADDRESS);
        assertThat(imported.geometry()).isEqualTo(geometry);
        assertThat(imported.geometry().srid()).isEqualTo(25833);
        assertThat(imported.geometry().wkb()).containsExactly(POINT_WKB);
    }

    @Test
    void given_an_imported_address_when_its_wkb_is_modified_then_the_imported_address_is_unchanged() {
        byte[] wkb = POINT_WKB.clone();
        ImportedAddress imported = new ImportedAddress(ADDRESS, new AreaGeometry(wkb, 25833));

        wkb[0] = 9;
        imported.geometry().wkb()[1] = 9;

        assertThat(imported.geometry().wkb()).containsExactly(POINT_WKB);
    }

    @Test
    void given_a_null_address_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new ImportedAddress(null, new AreaGeometry(POINT_WKB, 25833)));
    }

    @Test
    void given_a_null_geometry_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new ImportedAddress(ADDRESS, null));
    }
}
