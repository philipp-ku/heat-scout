package de.myheatplan.archfixtures.adapters.search;

import de.myheatplan.archfixtures.domain.search.CompliantSearchArea;
import de.myheatplan.archfixtures.domain.shared.CompliantFixtureId;
import de.myheatplan.archfixtures.usecases.search.CompliantFindArea;

/** Compliant: adapter implementing a use case port of its own slice. */
public class CompliantFindAreaAdapter implements CompliantFindArea {

    @Override
    public CompliantSearchArea find(CompliantFixtureId id) {
        return new CompliantSearchArea(id);
    }
}
