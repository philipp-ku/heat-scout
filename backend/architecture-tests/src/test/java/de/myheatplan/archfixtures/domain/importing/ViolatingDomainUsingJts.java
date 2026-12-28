package de.myheatplan.archfixtures.domain.importing;

import org.locationtech.jts.geom.Geometry;

/** Violates the framework rule: domain depends on JTS. */
public class ViolatingDomainUsingJts {

    Geometry geometry;
}
