package de.myheatplan.archfixtures.adapters.search;

import de.myheatplan.archfixtures.app.api.CompliantApiApplication;

/** Violates the layer rule: nothing may depend on the app layer. */
public class ViolatingAdapterUsingApp {

    CompliantApiApplication application;
}
