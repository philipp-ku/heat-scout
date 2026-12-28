package de.myheatplan.archfixtures.usecases.leads;

import de.myheatplan.archfixtures.domain.search.CompliantSearchArea;

/** Violates the slice rule: the leads slice depends on the internals of the search slice. */
public class ViolatingLeadsUsingSearchSlice {

    CompliantSearchArea area;
}
