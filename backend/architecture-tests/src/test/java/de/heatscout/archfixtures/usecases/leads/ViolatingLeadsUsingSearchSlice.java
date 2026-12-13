package de.heatscout.archfixtures.usecases.leads;

import de.heatscout.archfixtures.domain.search.CompliantSearchArea;

/** Violates the slice rule: the leads slice depends on the internals of the search slice. */
public class ViolatingLeadsUsingSearchSlice {

    CompliantSearchArea area;
}
