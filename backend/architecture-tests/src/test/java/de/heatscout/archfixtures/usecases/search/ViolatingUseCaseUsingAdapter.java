package de.heatscout.archfixtures.usecases.search;

import de.heatscout.archfixtures.adapters.search.CompliantFindAreaAdapter;

/** Violates the layer rule: use case depends on adapters. */
public class ViolatingUseCaseUsingAdapter {

    CompliantFindAreaAdapter adapter;
}
