package de.heatscout.archfixtures.usecases.search;

import de.heatscout.archfixtures.domain.search.CompliantSearchArea;
import de.heatscout.archfixtures.domain.shared.CompliantFixtureId;

/** Compliant: use case depending on its own slice in the domain and on the shared slice. */
public interface CompliantFindArea {

    CompliantSearchArea find(CompliantFixtureId id);
}
