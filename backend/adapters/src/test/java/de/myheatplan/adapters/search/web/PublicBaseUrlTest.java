package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Public address of the app for absolute URLs (#75, decision 1): absolute http or https URL without trailing slash. */
class PublicBaseUrlTest {

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"http://localhost:5173", "https://myheatplan.example"})
    void given_an_absolute_http_or_https_address_when_created_then_it_is_kept(String address) {
        assertThat(new PublicBaseUrl(address).value()).isEqualTo(address);
    }

    @ParameterizedTest(name = "{0}/")
    @ValueSource(strings = {"http://localhost:5173", "https://myheatplan.example"})
    void given_an_address_with_a_trailing_slash_when_created_then_the_slash_is_removed(String address) {
        assertThat(new PublicBaseUrl(address + "/").value()).isEqualTo(address);
    }

    @ParameterizedTest(name = "[{0}]")
    @NullSource
    @ValueSource(
            strings = {
                // empty
                "",
                " ",
                // relative
                "/heat",
                "myheatplan.example",
                "//myheatplan.example",
                // other schemes
                "ftp://myheatplan.example",
                "file:///srv/myheatplan",
                "localhost:5173",
                // no host or not a URL
                "https://",
                "https:myheatplan.example",
                "https://myheat plan.example",
                // query and fragment
                "https://myheatplan.example?city=berlin",
                "https://myheatplan.example/?city=berlin",
                "https://myheatplan.example#map",
                "https://myheatplan.example/#map"
            })
    void given_an_invalid_address_when_created_then_it_is_rejected(String address) {
        assertThatIllegalArgumentException().isThrownBy(() -> new PublicBaseUrl(address));
    }
}
