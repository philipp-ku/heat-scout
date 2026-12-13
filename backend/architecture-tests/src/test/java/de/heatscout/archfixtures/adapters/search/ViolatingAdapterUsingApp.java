package de.heatscout.archfixtures.adapters.search;

import de.heatscout.archfixtures.app.api.CompliantApiApplication;

/** Violates the layer rule: nothing may depend on the app layer. */
public class ViolatingAdapterUsingApp {

    CompliantApiApplication application;
}
