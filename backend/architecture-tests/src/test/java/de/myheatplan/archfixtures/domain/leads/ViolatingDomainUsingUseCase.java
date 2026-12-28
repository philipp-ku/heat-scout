package de.myheatplan.archfixtures.domain.leads;

import de.myheatplan.archfixtures.usecases.leads.CompliantSubmitLead;

/** Violates the layer rule: domain depends on use cases. */
public class ViolatingDomainUsingUseCase {

    CompliantSubmitLead submitLead;
}
