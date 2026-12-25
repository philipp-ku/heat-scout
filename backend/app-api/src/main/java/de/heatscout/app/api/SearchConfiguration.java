package de.heatscout.app.api;

import de.heatscout.adapters.search.postgis.JdbcAddressCandidates;
import de.heatscout.adapters.search.postgis.JdbcCoveredPostcodes;
import de.heatscout.adapters.search.postgis.JdbcHeatSupplyAreaCandidates;
import de.heatscout.adapters.search.postgis.JdbcHeatSupplyTiles;
import de.heatscout.adapters.search.postgis.JdbcNearestAddresses;
import de.heatscout.adapters.search.web.AddressSearchController;
import de.heatscout.adapters.search.web.ApiProblemHandler;
import de.heatscout.adapters.search.web.HeatSupplyAreaLookupController;
import de.heatscout.adapters.search.web.HeatSupplyTileController;
import de.heatscout.adapters.search.web.NearestAddressController;
import de.heatscout.adapters.search.web.PublicBaseUrl;
import de.heatscout.usecases.search.AddressCandidates;
import de.heatscout.usecases.search.CoveredPostcodes;
import de.heatscout.usecases.search.FindNearestAddress;
import de.heatscout.usecases.search.HeatSupplyAreaCandidates;
import de.heatscout.usecases.search.HeatSupplyTiles;
import de.heatscout.usecases.search.LookUpHeatSupplyArea;
import de.heatscout.usecases.search.NearestAddressDistance;
import de.heatscout.usecases.search.NearestAddresses;
import de.heatscout.usecases.search.SearchAddress;
import de.heatscout.usecases.search.SearchAddressSettings;
import de.heatscout.usecases.shared.BoundaryTolerance;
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
    PublicBaseUrl publicBaseUrl(@Value("${heatscout.public-base-url}") String address) {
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
