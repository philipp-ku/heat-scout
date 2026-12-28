package de.myheatplan.archfixtures.usecases.leads;

import de.myheatplan.archfixtures.domain.shared.CompliantFixtureId;

/** Compliant: use case depending on the shared slice. */
public interface CompliantSubmitLead {

    void submit(CompliantFixtureId id);
}
