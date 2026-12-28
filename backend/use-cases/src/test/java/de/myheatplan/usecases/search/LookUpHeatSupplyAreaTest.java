package de.myheatplan.usecases.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.domain.search.AreaCandidate;
import de.myheatplan.domain.search.AreaLookupResult;
import de.myheatplan.domain.search.AreaRelation;
import de.myheatplan.domain.search.LookedUpArea;
import de.myheatplan.domain.search.LookupResultKind;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyArea;
import de.myheatplan.domain.shared.heatsupply.HeatSupplyCategory;
import de.myheatplan.domain.shared.heatsupply.SourceReference;
import de.myheatplan.domain.shared.heatsupply.StatementKind;
import de.myheatplan.domain.shared.heatsupply.SupplyStatement;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;
import java.time.Year;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Use case of the heat supply area lookup (#72 criteria 1, 3 and 4): asks the port for the candidates of the
 * location within the configured tolerance and applies the boundary rules. The port is a fake; no database.
 */
class LookUpHeatSupplyAreaTest {

    private static final LookupLocation LOCATION = new LookupLocation(new byte[] {1, 1, 0, 0, 0, 7});
    private static final BoundaryTolerance TOLERANCE = new BoundaryTolerance(10.0);
    private static final HeatSupplyArea AREA = new HeatSupplyArea(
            City.HAMBURG,
            new SourceReference("DS-HH-04", "4711"),
            List.of(new SupplyStatement(
                    StatementKind.TARGET,
                    Year.of(2040),
                    HeatSupplyCategory.HEAT_NETWORK_PLANNED,
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty())));
    private static final List<Year> HAMBURG_UNCOVERED_YEARS =
            List.of(Year.of(2025), Year.of(2030), Year.of(2035), Year.of(2045));

    @Test
    void given_a_location_when_looking_up_then_the_port_gets_the_location_and_the_configured_tolerance() {
        FakeCandidates candidates = new FakeCandidates(List.of());

        new LookUpHeatSupplyArea(candidates, TOLERANCE).lookUp(LOCATION);

        assertThat(candidates.location).isEqualTo(LOCATION);
        assertThat(candidates.tolerance).isEqualTo(TOLERANCE);
    }

    @Test
    void given_a_candidate_containing_the_location_when_looking_up_then_the_result_is_inside() {
        FakeCandidates candidates = new FakeCandidates(List.of(new AreaCandidate(AREA, true, 0.0)));

        AreaLookupResult result = new LookUpHeatSupplyArea(candidates, TOLERANCE).lookUp(LOCATION);

        assertThat(result)
                .isEqualTo(new AreaLookupResult(
                        LookupResultKind.INSIDE,
                        false,
                        List.of(new LookedUpArea(AREA, AreaRelation.CONTAINS, HAMBURG_UNCOVERED_YEARS))));
    }

    @Test
    void given_only_a_candidate_near_the_location_when_looking_up_then_the_result_is_the_nearest_area() {
        FakeCandidates candidates = new FakeCandidates(List.of(new AreaCandidate(AREA, false, 3.0)));

        AreaLookupResult result = new LookUpHeatSupplyArea(candidates, TOLERANCE).lookUp(LOCATION);

        assertThat(result)
                .isEqualTo(new AreaLookupResult(
                        LookupResultKind.NEAREST,
                        false,
                        List.of(new LookedUpArea(AREA, AreaRelation.NEAREST, HAMBURG_UNCOVERED_YEARS))));
    }

    @Test
    void given_no_candidate_when_looking_up_then_the_result_is_no_information() {
        AreaLookupResult result = new LookUpHeatSupplyArea(new FakeCandidates(List.of()), TOLERANCE).lookUp(LOCATION);

        assertThat(result).isEqualTo(AreaLookupResult.noInformation());
    }

    @Test
    void given_a_failing_port_when_looking_up_then_its_exception_propagates() {
        IllegalStateException failure = new IllegalStateException("database unreachable");
        HeatSupplyAreaCandidates failing = (location, tolerance) -> {
            throw failure;
        };

        assertThatThrownBy(() -> new LookUpHeatSupplyArea(failing, TOLERANCE).lookUp(LOCATION))
                .isSameAs(failure);
    }

    /** Fake port: returns fixed candidates and records the arguments of the last call. */
    private static final class FakeCandidates implements HeatSupplyAreaCandidates {

        private final List<AreaCandidate> result;
        private LookupLocation location;
        private BoundaryTolerance tolerance;

        private FakeCandidates(List<AreaCandidate> result) {
            this.result = result;
        }

        @Override
        public List<AreaCandidate> within(LookupLocation location, BoundaryTolerance tolerance) {
            this.location = location;
            this.tolerance = tolerance;
            return result;
        }
    }
}
