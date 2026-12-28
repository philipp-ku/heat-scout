package de.myheatplan.archfixtures.usecases.search;

import de.myheatplan.archfixtures.adapters.search.CompliantFindAreaAdapter;

/** Violates the layer rule: use case depends on adapters. */
public class ViolatingUseCaseUsingAdapter {

    CompliantFindAreaAdapter adapter;
}
