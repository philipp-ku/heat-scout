package de.heatscout.archfixtures.usecases.leads;

import de.heatscout.archfixtures.domain.shared.CompliantFixtureId;

/** Compliant: use case depending on the shared slice. */
public interface CompliantSubmitLead {

    void submit(CompliantFixtureId id);
}
