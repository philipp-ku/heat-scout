package de.myheatplan.adapters.importing.berlin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BerlinWfsSettingsTest {

    private static final URI BASE_URL = URI.create("https://gdi.berlin.de/services/wfs/waermeplanung");
    private static final int PAGE_SIZE = 5_000;
    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    @Test
    void given_valid_values_when_created_then_all_are_kept() {
        BerlinWfsSettings settings = new BerlinWfsSettings(BASE_URL, PAGE_SIZE, TIMEOUT);

        assertThat(settings.baseUrl()).isEqualTo(BASE_URL);
        assertThat(settings.pageSize()).isEqualTo(PAGE_SIZE);
        assertThat(settings.timeout()).isEqualTo(TIMEOUT);
    }

    @Test
    void given_the_defaults_when_read_then_they_point_to_the_berlin_service_with_5000_features_and_60_seconds() {
        BerlinWfsSettings defaults = BerlinWfsSettings.defaults();

        assertThat(defaults.baseUrl()).isEqualTo(URI.create("https://gdi.berlin.de/services/wfs/waermeplanung"));
        assertThat(defaults.pageSize()).isEqualTo(5_000);
        assertThat(defaults.timeout()).isEqualTo(Duration.ofSeconds(60));
    }

    @Test
    void given_a_null_base_url_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BerlinWfsSettings(null, PAGE_SIZE, TIMEOUT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://127.0.0.1:8080/services/wfs/waermeplanung", "https://gdi.berlin.de/wfs"})
    void given_an_absolute_http_or_https_base_url_when_created_then_it_is_valid(String baseUrl) {
        assertThatCode(() -> new BerlinWfsSettings(URI.create(baseUrl), PAGE_SIZE, TIMEOUT))
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "services/wfs/waermeplanung",
                "/services/wfs/waermeplanung",
                "ftp://gdi.berlin.de/services/wfs/waermeplanung",
                "file:///tmp/waermeplanung.xml"
            })
    void given_a_relative_or_non_http_base_url_when_created_then_it_fails(String baseUrl) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new BerlinWfsSettings(URI.create(baseUrl), PAGE_SIZE, TIMEOUT));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 1_000_000})
    void given_a_page_size_at_the_bounds_when_created_then_it_is_valid(int pageSize) {
        assertThatCode(() -> new BerlinWfsSettings(BASE_URL, pageSize, TIMEOUT)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 1_000_001})
    void given_a_page_size_outside_1_to_1000000_when_created_then_it_fails(int pageSize) {
        assertThatIllegalArgumentException().isThrownBy(() -> new BerlinWfsSettings(BASE_URL, pageSize, TIMEOUT));
    }

    @Test
    void given_a_null_timeout_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new BerlinWfsSettings(BASE_URL, PAGE_SIZE, null));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void given_a_zero_or_negative_timeout_when_created_then_it_fails(long millis) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new BerlinWfsSettings(BASE_URL, PAGE_SIZE, Duration.ofMillis(millis)));
    }

    @Test
    void given_a_timeout_of_one_millisecond_when_created_then_it_is_valid() {
        assertThatCode(() -> new BerlinWfsSettings(BASE_URL, PAGE_SIZE, Duration.ofMillis(1)))
                .doesNotThrowAnyException();
    }
}
