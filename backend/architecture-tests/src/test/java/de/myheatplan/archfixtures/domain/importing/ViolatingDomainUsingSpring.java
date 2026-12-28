package de.myheatplan.archfixtures.domain.importing;

import org.springframework.stereotype.Component;

/** Violates the framework rule: domain depends on Spring. */
@Component
public class ViolatingDomainUsingSpring {}
