package de.myheatplan.app.api;

import de.myheatplan.adapters.search.postgis.JdbcAddressCandidates;
import de.myheatplan.adapters.search.postgis.JdbcCoveredPostcodes;
import de.myheatplan.adapters.search.postgis.JdbcHeatSupplyAreaCandidates;
import de.myheatplan.adapters.search.postgis.JdbcHeatSupplyTiles;
import de.myheatplan.adapters.search.postgis.JdbcNearestAddresses;
import de.myheatplan.adapters.search.web.AddressSearchController;
import de.myheatplan.adapters.search.web.ApiProblemHandler;
import de.myheatplan.adapters.search.web.HeatSupplyAreaLookupController;
import de.myheatplan.adapters.search.web.HeatSupplyTileController;
import de.myheatplan.adapters.search.web.NearestAddressController;
import de.myheatplan.adapters.search.web.PublicBaseUrl;
import de.myheatplan.usecases.search.AddressCandidates;
import de.myheatplan.usecases.search.CoveredPostcodes;
import de.myheatplan.usecases.search.FindNearestAddress;
import de.myheatplan.usecases.search.HeatSupplyAreaCandidates;
import de.myheatplan.usecases.search.HeatSupplyTiles;
import de.myheatplan.usecases.search.LookUpHeatSupplyArea;
import de.myheatplan.usecases.search.NearestAddressDistance;
import de.myheatplan.usecases.search.NearestAddresses;
import de.myheatplan.usecases.search.SearchAddress;
import de.myheatplan.usecases.search.SearchAddressSettings;
import de.myheatplan.usecases.shared.BoundaryTolerance;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Wires the heat supply area lookup (#72), the address search (#71), the nearest address (#123), the heat supply tiles
 * (#75) and the problem details of the API (ADR-0013).
 */
@Configuration
@EnableConfigurationProperties(SearchProperties.class)
public class SearchConfiguration {

    /** One tolerance for the heat supply area lookup and the building check lookup (ADR-0015). */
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
    SearchAddressSettings searchAddressSettings(SearchProperties properties) {
        return new SearchAddressSettings(
                properties.addressSimilarityThreshold(),
                properties.addressResultLimit(),
                properties.addressCandidatePoolSize());
    }

    @Bean
    AddressCandidates addressCandidates(JdbcClient jdbcClient, TransactionTemplate transactionTemplate) {
        return new JdbcAddressCandidates(jdbcClient, transactionTemplate);
    }

    @Bean
    CoveredPostcodes coveredPostcodes(JdbcClient jdbcClient) {
        return new JdbcCoveredPostcodes(jdbcClient);
    }

    @Bean
    SearchAddress searchAddress(
            AddressCandidates candidates, CoveredPostcodes coveredPostcodes, SearchAddressSettings settings) {
        return new SearchAddress(candidates, coveredPostcodes, settings);
    }

    @Bean
    AddressSearchController addressSearchController(SearchAddress searchAddress) {
        return new AddressSearchController(searchAddress);
    }

    @Bean
    NearestAddressDistance nearestAddressDistance(SearchProperties properties) {
        return new NearestAddressDistance(properties.nearestAddressMaxMetres());
    }

    @Bean
    NearestAddresses nearestAddresses(JdbcClient jdbcClient) {
        return new JdbcNearestAddresses(jdbcClient);
    }

    @Bean
    FindNearestAddress findNearestAddress(NearestAddresses addresses, NearestAddressDistance maximum) {
        return new FindNearestAddress(addresses, maximum);
    }

    @Bean
    NearestAddressController nearestAddressController(FindNearestAddress findNearestAddress) {
        return new NearestAddressController(findNearestAddress);
    }

    /** Has no default on purpose, so a missing address stops the start (see {@code application.yml}). */
    @Bean
    PublicBaseUrl publicBaseUrl(@Value("${myheatplan.public-base-url}") String address) {
        return new PublicBaseUrl(address);
    }

    @Bean
    HeatSupplyTiles heatSupplyTiles(JdbcClient jdbcClient) {
        return new JdbcHeatSupplyTiles(jdbcClient);
    }

    @Bean
    HeatSupplyTileController heatSupplyTileController(HeatSupplyTiles heatSupplyTiles, PublicBaseUrl publicBaseUrl) {
        return new HeatSupplyTileController(heatSupplyTiles, publicBaseUrl);
    }

    @Bean
    ApiProblemHandler apiProblemHandler() {
        return new ApiProblemHandler();
    }
}
