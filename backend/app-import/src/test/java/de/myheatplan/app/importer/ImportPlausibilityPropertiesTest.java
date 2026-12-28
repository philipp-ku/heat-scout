package de.myheatplan.app.importer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import de.myheatplan.usecases.importing.MaxAreaDrop;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit test of the plausibility settings per source (#59, criterion 4). */
class ImportPlausibilityPropertiesTest {

    @Test
    void given_a_configured_source_when_asked_for_its_max_area_drop_then_it_has_the_configured_percent() {
        ImportPlausibilityProperties properties =
                new ImportPlausibilityProperties(Map.of(ImportSourceNames.BERLIN, 30, ImportSourceNames.HAMBURG, 10));

        assertThat(properties.maxAreaDropFor(ImportSourceNames.BERLIN)).isEqualTo(new MaxAreaDrop(30));
        assertThat(properties.maxAreaDropFor(ImportSourceNames.HAMBURG)).isEqualTo(new MaxAreaDrop(10));
    }

    @Test
    void given_no_value_for_the_source_when_asked_for_its_max_area_drop_then_it_fails_naming_the_property() {
        ImportPlausibilityProperties properties =
                new ImportPlausibilityProperties(Map.of(ImportSourceNames.HAMBURG, 20));

        assertThatIllegalStateException()
                .isThrownBy(() -> properties.maxAreaDropFor(ImportSourceNames.BERLIN))
                .withMessage("myheatplan.import.max-area-drop-percent.berlin must be set");
    }

    @Test
    void given_no_values_at_all_when_asked_for_a_max_area_drop_then_it_fails_naming_the_property() {
        ImportPlausibilityProperties properties = new ImportPlausibilityProperties(null);

        assertThatIllegalStateException()
                .isThrownBy(() -> properties.maxAreaDropFor(ImportSourceNames.HAMBURG))
                .withMessage("myheatplan.import.max-area-drop-percent.hamburg must be set");
    }

    @Test
    void given_a_value_outside_0_to_100_when_asked_for_the_max_area_drop_then_it_is_rejected() {
        ImportPlausibilityProperties properties =
                new ImportPlausibilityProperties(Map.of(ImportSourceNames.BERLIN, 101));

        assertThatIllegalArgumentException().isThrownBy(() -> properties.maxAreaDropFor(ImportSourceNames.BERLIN));
    }
}
