package de.heatscout.adapters.importing.hamburg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HamburgWfsSettingsTest {

    private static final URI BASE_URL = URI.create("https://geodienste.hamburg.de/wfs_zielszenario_kwp");

    @Test
    void given_the_defaults_then_they_point_to_the_ds_hh_04_service_with_a_timeout_of_five_minutes() {
        HamburgWfsSettings settings = HamburgWfsSettings.defaults();

        assertThat(settings.baseUrl()).isEqualTo(BASE_URL);
        assertThat(settings.timeout()).isEqualTo(Duration.ofMinutes(5));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://geodienste.hamburg.de/wfs_zielszenario_kwp", "http://127.0.0.1:8080/wfs"})
    void given_an_absolute_http_or_https_url_and_a_positive_timeout_when_created_then_both_are_kept(String url) {
        HamburgWfsSettings settings = new HamburgWfsSettings(URI.create(url), Duration.ofSeconds(1));

        assertThat(settings.baseUrl()).isEqualTo(URI.create(url));
        assertThat(settings.timeout()).isEqualTo(Duration.ofSeconds(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://geodienste.hamburg.de/wfs_zielszenario_kwp", "file:///tmp/wfs.xml"})
    void given_a_url_with_another_scheme_when_created_then_it_fails(String url) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HamburgWfsSettings(URI.create(url), Duration.ofSeconds(1)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"wfs_zielszenario_kwp", "/wfs_zielszenario_kwp", "//geodienste.hamburg.de/wfs"})
    void given_a_relative_url_when_created_then_it_fails(String url) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HamburgWfsSettings(URI.create(url), Duration.ofSeconds(1)));
    }

    @Test
    void given_a_zero_timeout_when_created_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new HamburgWfsSettings(BASE_URL, Duration.ZERO));
    }

    @Test
    void given_a_negative_timeout_when_created_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new HamburgWfsSettings(BASE_URL, Duration.ofSeconds(-1)));
    }

    @Test
    void given_a_null_base_url_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HamburgWfsSettings(null, Duration.ofSeconds(1)));
    }

    @Test
    void given_a_null_timeout_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HamburgWfsSettings(BASE_URL, null));
    }
}
