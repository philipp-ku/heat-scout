package de.myheatplan.app.api;

import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.BERLIN_SOURCE;
import static de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures.BUILDINGS;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.BERLIN_SRID;
import static de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures.square;
import static org.assertj.core.api.Assertions.assertThat;

import de.myheatplan.adapters.buildingcheck.postgis.BuildingCheckFixtures;
import de.myheatplan.adapters.buildingcheck.postgis.JdbcBuildingCheckCandidates;
import de.myheatplan.adapters.buildingcheck.web.BuildingCheckLookupController;
import de.myheatplan.adapters.search.postgis.HeatSupplyAreaFixtures;
import de.myheatplan.adapters.shared.postgis.PostgisContainers;
import de.myheatplan.domain.buildingcheck.BuildingCheckResult;
import de.myheatplan.domain.buildingcheck.FactRelation;
import de.myheatplan.domain.buildingcheck.LookedUpFact;
import de.myheatplan.domain.shared.buildingcheck.BuildingCheckKind;
import de.myheatplan.domain.shared.buildingcheck.BuildingType;
import de.myheatplan.domain.shared.buildingcheck.BuildingTypeCategory;
import de.myheatplan.domain.shared.heatsupply.City;
import de.myheatplan.usecases.buildingcheck.BuildingCheckCandidates;
import de.myheatplan.usecases.buildingcheck.LookUpBuildingCheck;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import de.myheatplan.usecases.shared.LookupLocation;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Context test of the building check wiring (#104): {@code BuildingCheckConfiguration} provides the port, the use
 * case and the controller. The lookup uses the existing setting {@code myheatplan.search.boundary-tolerance-metres}
 * (decision 5), here 20 m instead of the default 10 m.
 */
@Testcontainers
@SpringBootTest(
        classes = ApiApplication.class,
        webEnvironment = WebEnvironment.NONE,
        properties = {
            "myheatplan.public-base-url=https://myheatplan.example",
            "myheatplan.search.boundary-tolerance-metres=20"
        })
class BuildingCheckConfigurationContextTest {

    /** Lower left corner and side of a square in Berlin (EPSG:25833). */
    private static final double MIN_X = 390000.0;

    private static final double MIN_Y = 5819000.0;
    private static final double SIDE = 2000.0;

    @Container
    @ServiceConnection
    private static final PostgreSQLContainer POSTGIS = PostgisContainers.newPostgisContainer();

    @Autowired
    private ApplicationContext context;

    @Autowired
    private BuildingCheckCandidates candidates;

    @Autowired
    private LookUpBuildingCheck lookUpBuildingCheck;

    @Autowired
    private DataSource dataSource;

    @Test
    void givenDefaultWiring_whenTheApiStarts_thenPortUseCaseAndControllerOfTheBuildingCheckAreAvailable() {
        assertThat(candidates).isInstanceOf(JdbcBuildingCheckCandidates.class);
        assertThat(lookUpBuildingCheck).isNotNull();
        assertThat(context.getBeansOfType(BuildingCheckLookupController.class)).hasSize(1);
        assertThat(context.getBeansOfType(BoundaryTolerance.class))
                .as("one tolerance for both lookups")
                .hasSize(1);
    }

    @Test
    void givenAConfiguredToleranceOf20Metres_whenLookingUp15MetresOutside_thenTheAreaIsTheNearestOne() {
        HeatSupplyAreaFixtures points = new HeatSupplyAreaFixtures(dataSource);
        points.deleteAll();
        BuildingCheckFixtures fixtures = new BuildingCheckFixtures(dataSource);
        fixtures.insertArea(
                fixtures.insertVersion(BERLIN_SOURCE, BUILDINGS, "ACTIVE"),
                City.BERLIN,
                "001001",
                new BuildingType(Optional.of(BuildingTypeCategory.DETACHED_HOUSE)),
                square(MIN_X, MIN_Y, SIDE),
                BERLIN_SRID);
        LookupLocation location = new LookupLocation(points.pointWkb(MIN_X + SIDE + 15, MIN_Y + SIDE / 2, BERLIN_SRID));

        BuildingCheckResult result = lookUpBuildingCheck.lookUp(location, City.BERLIN);

        assertThat(result.factOf(BuildingCheckKind.BUILDING_TYPE))
                .map(LookedUpFact::relation)
                .contains(FactRelation.NEAREST);
    }
}
