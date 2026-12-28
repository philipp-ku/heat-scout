package de.myheatplan.archfixtures.app.api;

import de.myheatplan.archfixtures.adapters.search.CompliantFindAreaAdapter;
import de.myheatplan.archfixtures.domain.search.CompliantSearchArea;
import de.myheatplan.archfixtures.usecases.leads.CompliantSubmitLead;

/** Compliant: the app layer may use all layers and all slices. */
public class CompliantApiApplication {

    CompliantFindAreaAdapter adapter;
    CompliantSubmitLead submitLead;
    CompliantSearchArea area;
}
