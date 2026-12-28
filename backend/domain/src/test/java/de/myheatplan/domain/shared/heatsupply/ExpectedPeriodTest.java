package de.myheatplan.domain.shared.heatsupply;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.time.Year;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ExpectedPeriodTest {

    @Test
    void given_only_a_start_year_when_created_then_it_is_valid() {
        // Hamburg "ab 2026"
        assertThatCode(() -> new ExpectedPeriod(Optional.of(Year.of(2026)), Optional.empty()))
                .doesNotThrowAnyException();
    }

    @Test
    void given_only_an_end_year_when_created_then_it_is_valid() {
        // Berlin "bis 2030"
        assertThatCode(() -> new ExpectedPeriod(Optional.empty(), Optional.of(Year.of(2030))))
                .doesNotThrowAnyException();
    }

    @Test
    void given_start_and_end_year_when_created_then_it_is_valid() {
        // Berlin "zwischen 2030 und 2035"
        assertThatCode(() -> new ExpectedPeriod(Optional.of(Year.of(2030)), Optional.of(Year.of(2035))))
                .doesNotThrowAnyException();
    }

    @Test
    void given_start_and_end_in_the_same_year_when_created_then_it_is_valid() {
        assertThatCode(() -> new ExpectedPeriod(Optional.of(Year.of(2030)), Optional.of(Year.of(2030))))
                .doesNotThrowAnyException();
    }

    @Test
    void given_no_bound_when_created_then_it_fails() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ExpectedPeriod(Optional.empty(), Optional.empty()));
    }

    @Test
    void given_an_end_year_before_the_start_year_when_created_then_it_fails() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ExpectedPeriod(Optional.of(Year.of(2035)), Optional.of(Year.of(2030))));
    }

    @Test
    void given_a_null_start_optional_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new ExpectedPeriod(null, Optional.of(Year.of(2030))));
    }

    @Test
    void given_a_null_end_optional_when_created_then_it_fails() {
        assertThatNullPointerException().isThrownBy(() -> new ExpectedPeriod(Optional.of(Year.of(2026)), null));
    }
}
