package de.heatscout.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.net.URI;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Unit test of the license of a data source (#52, US-105). */
class LicenseTest {

    private static final String ID = "dl-de/zero-2-0";
    private static final String NAME = "Datenlizenz Deutschland – Zero – Version 2.0";
    private static final URI URL = URI.create("https://www.govdata.de/dl-de/zero-2-0");

    @Test
    void given_id_name_and_absolute_https_url_when_created_then_all_are_kept() {
        License license = new License(ID, NAME, URL);

        assertThat(license.id()).isEqualTo(ID);
        assertThat(license.name()).isEqualTo(NAME);
        assertThat(license.url()).isEqualTo(URL);
    }

    @Test
    void given_an_absolute_http_url_when_created_then_it_is_accepted() {
        URI httpUrl = URI.create("http://www.govdata.de/dl-de/zero-2-0");

        assertThat(new License(ID, NAME, httpUrl).url()).isEqualTo(httpUrl);
    }

    @Test
    void given_a_null_id_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new License(null, NAME, URL));
    }

    @Test
    void given_a_null_name_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new License(ID, null, URL));
    }

    @Test
    void given_a_null_url_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new License(ID, NAME, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_id_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new License(blank, NAME, URL));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void given_a_blank_name_when_created_then_it_fails(String blank) {
        assertThatIllegalArgumentException().isThrownBy(() -> new License(ID, blank, URL));
    }

    @ParameterizedTest
    @ValueSource(strings = {"dl-de/zero-2-0", "/dl-de/zero-2-0", "//www.govdata.de/dl-de/zero-2-0"})
    void given_a_relative_url_when_created_then_it_fails(String relative) {
        assertThatIllegalArgumentException().isThrownBy(() -> new License(ID, NAME, URI.create(relative)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://www.govdata.de/dl-de/zero-2-0", "mailto:info@govdata.de", "file:/tmp/license"})
    void given_an_absolute_url_that_is_not_http_or_https_when_created_then_it_fails(String otherScheme) {
        assertThatIllegalArgumentException().isThrownBy(() -> new License(ID, NAME, URI.create(otherScheme)));
    }
}
