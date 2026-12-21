package de.heatscout.app.api;

import de.heatscout.adapters.search.postgis.JdbcHeatSupplyAreaCandidates;
import de.heatscout.adapters.search.web.ApiProblemHandler;
import de.heatscout.adapters.search.web.HeatSupplyAreaLookupController;
import de.heatscout.usecases.search.BoundaryTolerance;
import de.heatscout.usecases.search.HeatSupplyAreaCandidates;
import de.heatscout.usecases.search.LookUpHeatSupplyArea;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Wires the heat supply area lookup (#72) and the problem details of the API (ADR-0013). */
@Configuration
@EnableConfigurationProperties(SearchProperties.class)
public class SearchConfiguration {

    @Bean
    BoundaryTolerance boundaryTolerance(SearchProperties properties) {
        return new BoundaryTolerance(properties.boundaryToleranceMetres());
    }

    @Bean
    HeatSupplyAreaCandidates heatSupplyAreaCandidates(JdbcClient jdbcClient) {
        return new JdbcHeatSupplyAreaCandidates(jdbcClient);
    }

    @Bean
    LookUpHeatSupplyArea lookUpHeatSupplyArea(HeatSupplyAreaCandidates candidates, BoundaryTolerance tolerance) {
        return new LookUpHeatSupplyArea(candidates, tolerance);
    }

    @Bean
    HeatSupplyAreaLookupController heatSupplyAreaLookupController(LookUpHeatSupplyArea lookUpHeatSupplyArea) {
        return new HeatSupplyAreaLookupController(lookUpHeatSupplyArea);
    }

    @Bean
    ApiProblemHandler apiProblemHandler() {
        return new ApiProblemHandler();
    }
}
