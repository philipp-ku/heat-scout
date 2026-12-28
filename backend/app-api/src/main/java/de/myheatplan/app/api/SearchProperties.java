package de.myheatplan.app.api;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the heat supply area lookup, the address search and the nearest address; the defaults live in {@code
 * application.yml}.
 *
 * @param boundaryToleranceMetres distance in metres within which areas around a location are considered (Q-005);
 *     also used by the building check lookup (ADR-0015)
 * @param addressSimilarityThreshold minimum trigram similarity of an address search candidate (#71)
 * @param addressResultLimit maximum number of addresses of an address search result (#71)
 * @param addressCandidatePoolSize maximum number of candidates an address search result is decided on, from the result
 *     limit to 200 (#84)
 * @param nearestAddressMaxMetres maximum distance in metres between a point and its nearest address (#123)
 */
@ConfigurationProperties("myheatplan.search")
public record SearchProperties(
        double boundaryToleranceMetres,
        double addressSimilarityThreshold,
        int addressResultLimit,
        int addressCandidatePoolSize,
        double nearestAddressMaxMetres) {}
