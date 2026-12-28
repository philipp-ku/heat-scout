package de.myheatplan.archfixtures.domain.search;

import de.myheatplan.archfixtures.domain.shared.CompliantFixtureId;

/** Compliant: domain class in the search slice that uses the shared slice. */
public record CompliantSearchArea(CompliantFixtureId id) {}
