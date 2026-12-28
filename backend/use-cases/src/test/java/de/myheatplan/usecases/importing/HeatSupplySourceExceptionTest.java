package de.myheatplan.usecases.importing;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class HeatSupplySourceExceptionTest {

    @Test
    void given_a_message_when_created_then_it_keeps_the_message() {
        HeatSupplySourceException exception = new HeatSupplySourceException("source unreachable");

        assertThat(exception).hasMessage("source unreachable").hasNoCause();
    }

    @Test
    void given_a_message_and_a_cause_when_created_then_it_keeps_both() {
        IOException cause = new IOException("connection reset");

        HeatSupplySourceException exception = new HeatSupplySourceException("source unreachable", cause);

        assertThat(exception).hasMessage("source unreachable").hasCause(cause);
    }
}
