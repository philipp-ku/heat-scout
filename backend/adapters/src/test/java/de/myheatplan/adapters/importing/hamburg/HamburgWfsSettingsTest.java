package de.myheatplan.adapters.importing.hamburg;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HamburgWfsSettingsTest {

    private static final URI BASE_URL = URI.create("https://geodienste.hamburg.de/wfs_zielszenario_kwp");
    private static final Path DOWNLOAD_DIRECTORY = Path.of("build", "wfs-downloads");

    @Test
    void given_the_defaults_then_they_point_to_the_ds_hh_04_service_with_a_timeout_of_five_minutes() {
        HamburgWfsSettings settings = HamburgWfsSettings.defaults();

        assertThat(settings.baseUrl()).isEqualTo(BASE_URL);
        assertThat(settings.timeout()).isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void given_the_defaults_then_responses_are_downloaded_into_the_java_temp_directory() {
        HamburgWfsSettings settings = HamburgWfsSettings.defaults();

        assertThat(settings.downloadDirectory()).isEqualTo(Path.of(System.getProperty("java.io.tmpdir")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://geodienste.hamburg.de/wfs_zielszenario_kwp", "http://127.0.0.1:8080/wfs"})
    void given_an_absolute_http_or_https_url_a_positive_timeout_and_a_directory_when_created_then_all_are_kept(
            String url) {
        HamburgWfsSettings settings =
                new HamburgWfsSettings(URI.create(url), Duration.ofSeconds(1), DOWNLOAD_DIRECTORY);

        assertThat(settings.baseUrl()).isEqualTo(URI.create(url));
        assertThat(settings.timeout()).isEqualTo(Duration.ofSeconds(1));
        assertThat(settings.downloadDirectory()).isEqualTo(DOWNLOAD_DIRECTORY);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://geodienste.hamburg.de/wfs_zielszenario_kwp", "file:///tmp/wfs.xml"})
    void given_a_url_with_another_scheme_when_created_then_it_fails(String url) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HamburgWfsSettings(URI.create(url), Duration.ofSeconds(1), DOWNLOAD_DIRECTORY));
    }

    @ParameterizedTest
    @ValueSource(strings = {"wfs_zielszenario_kwp", "/wfs_zielszenario_kwp", "//geodienste.hamburg.de/wfs"})
    void given_a_relative_url_when_created_then_it_fails(String url) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HamburgWfsSettings(URI.create(url), Duration.ofSeconds(1), DOWNLOAD_DIRECTORY));
    }

    @Test
    void given_a_zero_timeout_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HamburgWfsSettings(BASE_URL, Duration.ZERO, DOWNLOAD_DIRECTORY));
    }

    @Test
    void given_a_negative_timeout_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HamburgWfsSettings(BASE_URL, Duration.ofSeconds(-1), DOWNLOAD_DIRECTORY));
    }

    @Test
    void given_a_null_base_url_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new HamburgWfsSettings(null, Duration.ofSeconds(1), DOWNLOAD_DIRECTORY));
    }

    @Test
    void given_a_null_timeout_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new HamburgWfsSettings(BASE_URL, null, DOWNLOAD_DIRECTORY));
    }

    @Test
    void given_a_null_download_directory_when_created_then_it_fails() {
        assertThatNullPointerException()
                .isThrownBy(() -> new HamburgWfsSettings(BASE_URL, Duration.ofSeconds(1), null));
    }
}
