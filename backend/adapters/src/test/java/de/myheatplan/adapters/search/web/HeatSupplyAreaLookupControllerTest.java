package de.myheatplan.adapters.search.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.tuple;

import de.myheatplan.adapters.shared.web.GeoJsonGeometry;
import de.myheatplan.adapters.shared.web.InvalidLocationException;
import de.myheatplan.domain.search.AreaCandidate;
import de.myheatplan.domain.search.AreaRelation;
import de.myheatplan.domain.search.LookupResultKind;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import de.myheatplan.usecases.search.HeatSupplyAreaCandidates;
import de.myheatplan.usecases.search.LookUpHeatSupplyArea;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;

/**
 * Controller of {@code POST /api/v1/heat-supply-areas/lookup} (#72): request → use case → response, with the real
 * use case and a fake port; no Spring context.
 */
class HeatSupplyAreaLookupControllerTest {

    private static final HeatSupplyArea HAMBURG_AREA = new HeatSupplyArea(
            City.HAMBURG,
            new SourceReference("DS-HH-04", "4711"),
            List.of(new SupplyStatement(
                    StatementKind.TARGET,
                    Year.of(2040),
                    HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty())));

    private final List<LookupLocation> requestedLocations = new ArrayList<>();
    private final HeatSupplyAreaCandidates candidates = (location, tolerance) -> {
        requestedLocations.add(location);
        return List.of(new AreaCandidate(HAMBURG_AREA, true, 0.0));
    };
    private final HeatSupplyAreaLookupController controller =
            new HeatSupplyAreaLookupController(new LookUpHeatSupplyArea(candidates, new BoundaryTolerance(10.0)));

    @Test
    void given_a_point_request_when_looking_up_then_the_use_case_result_is_returned_as_response()
            throws ParseException {
        HeatSupplyAreaLookupRequest request =
                new HeatSupplyAreaLookupRequest(new GeoJsonGeometry("Point", List.of(9.99619, 53.55074)));

        HeatSupplyAreaLookupResponse response = controller.lookUp(request);

        assertThat(response.result()).isEqualTo(LookupResultKind.INSIDE);
        assertThat(response.boundary()).isFalse();
        assertThat(response.areas())
                .extracting(LookedUpAreaResponse::relation, LookedUpAreaResponse::areaKey)
                .containsExactly(tuple(AreaRelation.CONTAINS, "4711"));
        assertThat(response.areas().getFirst().uncoveredYears()).containsExactly(2025, 2030, 2035, 2045);
        assertThat(requestedLocations).hasSize(1);
        assertThat(new WKBReader().read(requestedLocations.getFirst().wkb()).getCoordinate())
                .isEqualTo(new Coordinate(9.99619, 53.55074));
    }

    @Test
    void given_a_polygon_request_when_looking_up_then_the_location_is_rejected_before_the_use_case() {
        HeatSupplyAreaLookupRequest request =
                new HeatSupplyAreaLookupRequest(new GeoJsonGeometry("Polygon", List.of(9.99619, 53.55074)));

        assertThatExceptionOfType(InvalidLocationException.class).isThrownBy(() -> controller.lookUp(request));
        assertThat(requestedLocations).isEmpty();
    }

    @Test
    void given_a_request_without_location_when_looking_up_then_the_location_is_rejected() {
        HeatSupplyAreaLookupRequest request = new HeatSupplyAreaLookupRequest(null);

        assertThatExceptionOfType(InvalidLocationException.class).isThrownBy(() -> controller.lookUp(request));
        assertThat(requestedLocations).isEmpty();
    }
}
