package de.myheatplan.app.api;

import de.myheatplan.adapters.buildingcheck.postgis.JdbcBuildingCheckCandidates;
import de.myheatplan.adapters.buildingcheck.web.BuildingCheckLookupController;
import de.myheatplan.usecases.buildingcheck.BuildingCheckCandidates;
import de.myheatplan.usecases.buildingcheck.LookUpBuildingCheck;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Wires the building check lookup (#104, ADR-0015). It uses the boundary tolerance of the heat supply area lookup from
 * {@link SearchConfiguration}.
 */
@Configuration
public class BuildingCheckConfiguration {

    @Bean
    BuildingCheckCandidates buildingCheckCandidates(JdbcClient jdbcClient) {
        return new JdbcBuildingCheckCandidates(jdbcClient);
    }

    @Bean
    LookUpBuildingCheck lookUpBuildingCheck(BuildingCheckCandidates candidates, BoundaryTolerance tolerance) {
        return new LookUpBuildingCheck(candidates, tolerance);
    }

    @Bean
    BuildingCheckLookupController buildingCheckLookupController(LookUpBuildingCheck lookUpBuildingCheck) {
        return new BuildingCheckLookupController(lookUpBuildingCheck);
    }
}
