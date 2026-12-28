package de.myheatplan.archfixtures.usecases.importing;

import java.sql.Connection;

/** Violates the framework rule: use case depends on JDBC. */
public class ViolatingUseCaseUsingJdbc {

    Connection connection;
}
