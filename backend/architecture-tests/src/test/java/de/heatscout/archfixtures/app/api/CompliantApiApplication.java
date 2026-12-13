package de.heatscout.archfixtures.app.api;

import de.heatscout.archfixtures.adapters.search.CompliantFindAreaAdapter;
import de.heatscout.archfixtures.domain.search.CompliantSearchArea;
import de.heatscout.archfixtures.usecases.leads.CompliantSubmitLead;

/** Compliant: the app layer may use all layers and all slices. */
public class CompliantApiApplication {

    CompliantFindAreaAdapter adapter;
    CompliantSubmitLead submitLead;
    CompliantSearchArea area;
}
