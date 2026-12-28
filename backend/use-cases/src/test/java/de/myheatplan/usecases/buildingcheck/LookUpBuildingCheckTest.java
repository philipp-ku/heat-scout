package de.myheatplan.usecases.buildingcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.myheatplan.domain.buildingcheck.BuildingCheckResult;
import de.myheatplan.domain.buildingcheck.FactCandidate;
import de.myheatplan.domain.buildingcheck.FactRelation;
import de.myheatplan.domain.buildingcheck.FactSource;
import de.myheatplan.domain.buildingcheck.LookedUpFact;
import de.myheatplan.domain.shared.DataDate;
import de.myheatplan.domain.shared.DataDateKind;
import de.myheatplan.domain.shared.License;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckFact;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpPotential;
import de.myheatplan.domain.shared.buildingcheck.HeatPumpType;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * Use case of the building check lookup (#104): asks the port for the candidates of the location and city within the
 * configured tolerance and applies the rule for the area. The port is a fake; no database.
 */
class LookUpBuildingCheckTest {

    private static final LookupLocation LOCATION = new LookupLocation(new byte[] {1, 1, 0, 0, 0, 7});
    private static final BoundaryTolerance TOLERANCE = new BoundaryTolerance(10.0);
    private static final BuildingCheckFact GROUND_SOURCE =
            new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(64));
    private static final BuildingCheckFact AIR_SOURCE =
            new HeatPumpPotential(HeatPumpType.AIR_SOURCE, OptionalInt.of(81));
    private static final FactSource SOURCE = new FactSource(
            "DS-HH-03",
            new License(
                    "dl-de/by-2-0",
                    "Datenlizenz Deutschland – Namensnennung – Version 2.0",
                    URI.create("https://www.govdata.de/dl-de/by-2-0")),
            Optional.of("Freie und Hansestadt Hamburg"),
            new DataDate(LocalDate.of(2026, 12, 24), DataDateKind.IMPORT_DATE));

    @ParameterizedTest
    @EnumSource(City.class)
    void given_a_location_and_a_city_when_looking_up_then_the_port_gets_both_and_the_configured_tolerance(City city) {
        FakeCandidates candidates = new FakeCandidates(List.of());

        new LookUpBuildingCheck(candidates, TOLERANCE).lookUp(LOCATION, city);

        assertThat(candidates.location).isEqualTo(LOCATION);
        assertThat(candidates.city).isEqualTo(city);
        assertThat(candidates.tolerance).isEqualTo(TOLERANCE);
    }

    @Test
    void given_candidates_when_looking_up_then_the_rule_for_the_area_is_applied_per_fact() {
        BuildingCheckFact neighbour = new HeatPumpPotential(HeatPumpType.GROUND_SOURCE, OptionalInt.of(10));
        FakeCandidates candidates = new FakeCandidates(List.of(
                new FactCandidate(neighbour, "1001", false, 2.0, SOURCE),
                new FactCandidate(GROUND_SOURCE, "1002", true, 0.0, SOURCE),
                new FactCandidate(AIR_SOURCE, "1001", false, 3.0, SOURCE)));

        BuildingCheckResult result = new LookUpBuildingCheck(candidates, TOLERANCE).lookUp(LOCATION, City.HAMBURG);

        assertThat(result)
                .isEqualTo(new BuildingCheckResult(
                        City.HAMBURG,
                        List.of(
                                new LookedUpFact(GROUND_SOURCE, FactRelation.CONTAINS, SOURCE),
                                new LookedUpFact(AIR_SOURCE, FactRelation.NEAREST, SOURCE))));
    }

    @ParameterizedTest
    @EnumSource(City.class)
    void given_no_candidate_when_looking_up_then_the_result_has_the_city_and_no_facts(City city) {
        BuildingCheckResult result =
                new LookUpBuildingCheck(new FakeCandidates(List.of()), TOLERANCE).lookUp(LOCATION, city);

        assertThat(result).isEqualTo(new BuildingCheckResult(city, List.of()));
    }

    @Test
    void given_a_failing_port_when_looking_up_then_its_exception_propagates() {
        IllegalStateException failure = new IllegalStateException("database unreachable");
        BuildingCheckCandidates failing = (location, city, tolerance) -> {
            throw failure;
        };

        assertThatThrownBy(() -> new LookUpBuildingCheck(failing, TOLERANCE).lookUp(LOCATION, City.BERLIN))
                .isSameAs(failure);
    }

    /** Fake port: returns fixed candidates and records the arguments of the last call. */
    private static final class FakeCandidates implements BuildingCheckCandidates {

        private final List<FactCandidate> result;
        private LookupLocation location;
        private City city;
        private BoundaryTolerance tolerance;

        private FakeCandidates(List<FactCandidate> result) {
            this.result = result;
        }

        @Override
        public List<FactCandidate> within(LookupLocation location, City city, BoundaryTolerance tolerance) {
            this.location = location;
            this.city = city;
            this.tolerance = tolerance;
            return result;
        }
    }
}
