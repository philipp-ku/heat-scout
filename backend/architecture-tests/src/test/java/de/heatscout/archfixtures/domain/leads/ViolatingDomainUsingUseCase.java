package de.heatscout.archfixtures.domain.leads;

import de.heatscout.archfixtures.usecases.leads.CompliantSubmitLead;

/** Violates the layer rule: domain depends on use cases. */
public class ViolatingDomainUsingUseCase {

    CompliantSubmitLead submitLead;
}
