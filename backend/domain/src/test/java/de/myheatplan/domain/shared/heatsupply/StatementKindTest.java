package de.myheatplan.domain.shared.heatsupply;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class StatementKindTest {

    @Test
    void values_are_exactly_those_of_ADR_0004_in_order() {
        assertThat(StatementKind.values())
                .containsExactly(StatementKind.STATUS_QUO, StatementKind.BASE_YEAR, StatementKind.TARGET);
    }
}
