package de.heatscout.archfixtures.adapters.search;

import de.heatscout.archfixtures.domain.search.CompliantSearchArea;
import de.heatscout.archfixtures.domain.shared.CompliantFixtureId;
import de.heatscout.archfixtures.usecases.search.CompliantFindArea;

/** Compliant: adapter implementing a use case port of its own slice. */
public class CompliantFindAreaAdapter implements CompliantFindArea {

    @Override
    public CompliantSearchArea find(CompliantFixtureId id) {
        return new CompliantSearchArea(id);
    }
}
