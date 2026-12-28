package de.myheatplan.archfixtures.domain.importing;

import org.hibernate.annotations.Immutable;

/** Violates the framework rule: domain depends on Hibernate. */
@Immutable
public class ViolatingDomainUsingHibernate {}
