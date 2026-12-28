package de.myheatplan.archfixtures.domain.buildingcheck;

import de.myheatplan.archfixtures.adapters.buildingcheck.CompliantBuildingAdapter;

/** Violates the layer rule: domain depends on adapters. */
public class ViolatingDomainUsingAdapter {

    CompliantBuildingAdapter adapter;
}
