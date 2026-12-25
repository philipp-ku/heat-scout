package de.heatscout.app.api;

import de.heatscout.adapters.buildingcheck.postgis.JdbcBuildingCheckCandidates;
import de.heatscout.adapters.buildingcheck.web.BuildingCheckLookupController;
import de.heatscout.usecases.buildingcheck.BuildingCheckCandidates;
import de.heatscout.usecases.buildingcheck.LookUpBuildingCheck;
import de.heatscout.usecases.shared.BoundaryTolerance;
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
