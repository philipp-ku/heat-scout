package de.heatscout.app.api;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the heat supply area lookup; the defaults live in {@code application.yml}.
 *
 * @param boundaryToleranceMetres distance in metres within which areas around a location are considered (Q-005)
 */
@ConfigurationProperties("heatscout.search")
public record SearchProperties(double boundaryToleranceMetres) {}
