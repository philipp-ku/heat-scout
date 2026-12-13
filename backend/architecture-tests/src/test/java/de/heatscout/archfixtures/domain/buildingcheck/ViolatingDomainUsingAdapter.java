package de.heatscout.archfixtures.domain.buildingcheck;

import de.heatscout.archfixtures.adapters.buildingcheck.CompliantBuildingAdapter;

/** Violates the layer rule: domain depends on adapters. */
public class ViolatingDomainUsingAdapter {

    CompliantBuildingAdapter adapter;
}
