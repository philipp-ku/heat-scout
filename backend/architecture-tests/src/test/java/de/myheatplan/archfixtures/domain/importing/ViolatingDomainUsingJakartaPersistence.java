package de.myheatplan.archfixtures.domain.importing;

import jakarta.persistence.Entity;

/** Violates the framework rule: domain depends on Jakarta Persistence. */
@Entity
public class ViolatingDomainUsingJakartaPersistence {}
